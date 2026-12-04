package com.fwms.donation;

import com.fwms.common.BusinessRuleException;
import com.fwms.common.NotFoundException;
import com.fwms.donation.DonationDtos.CreateDonationRequest;
import com.fwms.donation.DonationDtos.DonationDto;
import com.fwms.donation.DonationDtos.NgoDto;
import com.fwms.donation.DonationDtos.UpdateStatusRequest;
import com.fwms.mess.Mess;
import com.fwms.mess.MessRepository;
import com.fwms.notification.NotificationService;
import com.fwms.user.User;
import com.fwms.user.UserRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The surplus-food workflow. An offer is only useful while the food is still safe to eat, so each
 * one carries a window and the hourly job expires whatever nobody collected.
 */
@Service
@Transactional(readOnly = true)
public class DonationService {

    private static final Logger LOG = LoggerFactory.getLogger(DonationService.class);

    /** Statuses from which an offer can still lapse. Once collected it never expires. */
    private static final Set<DonationStatus> EXPIRABLE =
            Set.of(DonationStatus.REPORTED, DonationStatus.NGO_NOTIFIED, DonationStatus.ACCEPTED);

    private final DonationRepository donations;
    private final NgoRepository ngos;
    private final MessRepository messes;
    private final UserRepository users;
    private final NotificationService notifications;
    private final Duration safeWindow;

    public DonationService(DonationRepository donations,
                           NgoRepository ngos,
                           MessRepository messes,
                           UserRepository users,
                           NotificationService notifications,
                           @Value("${fwms.donation.safe-window-hours:4}") long safeWindowHours) {
        this.donations = donations;
        this.ngos = ngos;
        this.messes = messes;
        this.users = users;
        this.notifications = notifications;
        this.safeWindow = Duration.ofHours(safeWindowHours);
    }

    public List<DonationDto> forMesses(Collection<Long> messIds) {
        List<DonationDto> out = new ArrayList<>();
        for (Long messId : messIds) {
            donations.findForMess(messId).forEach(row -> out.add(toDto(row)));
        }
        return out;
    }

    public List<DonationDto> all() {
        return donations.findAllDetailed().stream().map(DonationService::toDto).toList();
    }

    public List<NgoDto> activeNgos() {
        return ngos.findByActiveTrueOrderByNameAsc().stream()
                .map(ngo -> new NgoDto(ngo.getId(), ngo.getName(), ngo.getPhone(), ngo.getCity()))
                .toList();
    }

    @Transactional
    public DonationDto report(Long messId, Long reportedByUserId, CreateDonationRequest request) {
        if (request.description() == null || request.description().isBlank()) {
            throw new BusinessRuleException("Describe what is available so an NGO knows what to collect.");
        }
        if (request.quantityKg() <= 0) {
            throw new BusinessRuleException("The quantity must be greater than zero.");
        }
        Mess mess = messes.findById(messId)
                .orElseThrow(() -> new NotFoundException("That mess does not exist."));
        User reportedBy = users.findById(reportedByUserId).orElse(null);
        LocalDateTime now = LocalDateTime.now();

        Donation row = new Donation();
        row.setMess(mess);
        row.setFoodDescription(request.description().strip());
        row.setQuantityKg(BigDecimal.valueOf(request.quantityKg()));
        row.setPickupLocation(mess.getName() + " service counter, " + mess.getLocation());
        row.setStatus(DonationStatus.REPORTED);
        row.setReportedAt(now);
        row.setAvailableUntil(now.plus(safeWindow));
        row.setReportedBy(reportedBy);
        Donation saved = donations.save(row);

        notifyNgos(saved);
        return toDto(saved);
    }

    /**
     * Moves an offer along. {@code messId} is null for an admin, who may act on any mess; a manager
     * passes their own, and an offer from another mess is then simply not found.
     */
    @Transactional
    public DonationDto updateStatus(Long donationId, Long messId, UpdateStatusRequest request) {
        Donation row = (messId == null
                ? donations.findById(donationId)
                : donations.findByIdAndMessId(donationId, messId))
                .orElseThrow(() -> new NotFoundException("That donation does not exist."));

        DonationStatus target = parseStatus(request.status());
        ensureTransitionAllowed(row.getStatus(), target);
        LocalDateTime now = LocalDateTime.now();

        if (request.ngoId() != null) {
            row.setNgo(ngos.findById(request.ngoId())
                    .orElseThrow(() -> new NotFoundException("That NGO does not exist.")));
        }
        if (request.pickupTime() != null && !request.pickupTime().isBlank()) {
            row.setPickupScheduledAt(LocalDateTime.parse(request.pickupTime()));
        }

        switch (target) {
            case NGO_NOTIFIED -> row.setNotifiedAt(now);
            case ACCEPTED -> {
                if (row.getNgo() == null) {
                    throw new BusinessRuleException("Name the NGO that accepted the offer.");
                }
                row.setAcceptedAt(now);
            }
            case PICKED_UP -> row.setPickedUpAt(now);
            case COMPLETED -> {
                row.setCompletedAt(now);
                if (row.getPickedUpAt() == null) {
                    row.setPickedUpAt(now);
                }
            }
            default -> {
                // REPORTED, CANCELLED and EXPIRED carry no extra timestamp of their own.
            }
        }
        row.setStatus(target);
        return toDto(donations.save(row));
    }

    /** Called by the hourly job: lapses offers whose safe window has closed. */
    @Transactional
    public int expireStale() {
        List<Donation> stale =
                donations.findByStatusInAndAvailableUntilBefore(EXPIRABLE, LocalDateTime.now());
        for (Donation row : stale) {
            row.setStatus(DonationStatus.EXPIRED);
        }
        if (!stale.isEmpty()) {
            donations.saveAll(stale);
            LOG.info("Expired {} donation offers whose collection window had closed.", stale.size());
        }
        return stale.size();
    }

    private void notifyNgos(Donation donation) {
        List<Ngo> active = ngos.findByActiveTrueOrderByNameAsc();
        if (active.isEmpty()) {
            return;
        }
        String body = donation.getQuantityKg().stripTrailingZeros().toPlainString()
                + " kg available from " + donation.getMess().getName()
                + " until " + donation.getAvailableUntil().toLocalTime()
                + ". " + donation.getFoodDescription();
        for (Ngo ngo : active) {
            notifications.notifyNgo(ngo, "Surplus food available", body, "DONATION", donation.getId());
        }
        donation.setStatus(DonationStatus.NGO_NOTIFIED);
        donation.setNotifiedAt(LocalDateTime.now());
    }

    private static void ensureTransitionAllowed(DonationStatus from, DonationStatus to) {
        if (from == to) {
            return;
        }
        boolean settled = from == DonationStatus.COMPLETED
                || from == DonationStatus.CANCELLED
                || from == DonationStatus.EXPIRED;
        if (settled) {
            throw new BusinessRuleException("This donation is already " + from.name().toLowerCase()
                    + " and cannot be changed.");
        }
    }

    private static DonationStatus parseStatus(String value) {
        if (value == null || value.isBlank()) {
            throw new BusinessRuleException("Say which status to move the donation to.");
        }
        try {
            return DonationStatus.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException("Unknown donation status: " + value);
        }
    }

    static DonationDto toDto(Donation row) {
        return new DonationDto(
                row.getId(),
                row.getMess().getId(),
                row.getMess().getName(),
                row.getFoodDescription(),
                row.getQuantityKg() == null ? 0 : row.getQuantityKg().doubleValue(),
                row.getNgo() == null ? null : row.getNgo().getId(),
                row.getNgo() == null ? null : row.getNgo().getName(),
                row.getStatus().name(),
                row.getPickupScheduledAt() == null ? null
                        : row.getPickupScheduledAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                row.getReportedAt() == null ? null
                        : row.getReportedAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
    }
}

package com.fwms.donation;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DonationRepository extends JpaRepository<Donation, Long> {

    @Query("""
            select d from Donation d
            join fetch d.mess
            left join fetch d.ngo
            where d.mess.id = :messId
            order by d.reportedAt desc, d.id desc
            """)
    List<Donation> findForMess(@Param("messId") Long messId);

    @Query("""
            select d from Donation d
            join fetch d.mess
            left join fetch d.ngo
            order by d.reportedAt desc, d.id desc
            """)
    List<Donation> findAllDetailed();

    Optional<Donation> findByIdAndMessId(Long id, Long messId);

    /** Offers whose window has closed but that were never collected; the hourly job expires these. */
    List<Donation> findByStatusInAndAvailableUntilBefore(Collection<DonationStatus> statuses, LocalDateTime cutoff);

    @Query("select coalesce(sum(d.quantityKg), 0) from Donation d where d.status = :status")
    java.math.BigDecimal sumQuantityByStatus(@Param("status") DonationStatus status);
}

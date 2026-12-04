package com.fwms.donation;

/** Surplus-food offers and the NGOs that collect them. */
public final class DonationDtos {

    private DonationDtos() {
    }

    public record CreateDonationRequest(String description, double quantityKg) {
    }

    public record UpdateStatusRequest(String status, Long ngoId, String pickupTime) {
    }

    public record DonationDto(
            Long id,
            Long messId,
            String messName,
            String description,
            double quantityKg,
            Long ngoId,
            String ngoName,
            String status,
            String pickupTime,
            String createdAt) {
    }

    public record NgoDto(Long id, String name, String phone, String city) {
    }
}

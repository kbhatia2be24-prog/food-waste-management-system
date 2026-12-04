package com.fwms.donation;

/**
 * The life of a surplus-food offer. EXPIRED is reached by the scheduled job when nobody collected
 * it before available_until, which keeps stale offers out of the NGO's list.
 */
public enum DonationStatus {
    REPORTED,
    NGO_NOTIFIED,
    ACCEPTED,
    PICKED_UP,
    COMPLETED,
    CANCELLED,
    EXPIRED
}

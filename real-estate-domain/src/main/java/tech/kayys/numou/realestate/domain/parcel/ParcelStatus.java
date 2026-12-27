package tech.kayys.numou.realestate.domain.parcel;

/**
 * Operational lifecycle of a parcel record inside Real Estate.
 *
 * <p>These values do not assert legal title, cadastral acceptance, planning
 * permission, possession, or regulatory compliance.</p>
 */
public enum ParcelStatus {
    RECORDED,
    ACTIVE,
    SUPERSEDED,
    RETIRED
}

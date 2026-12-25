package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.NumberFormat
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ListingPurpose(val label: String) {
    RENT("For Rent"),
    SALE("For Sale");

    companion object {
        fun fromRaw(raw: String?): ListingPurpose =
            entries.firstOrNull { it.name == raw } ?: RENT
    }
}

enum class PropertyType(val label: String) {
    APARTMENT("Apartment"),
    HOUSE("House"),
    CONDOMINIUM("Condominium"),
    VILLA("Villa"),
    STUDIO("Studio"),
    OFFICE("Office"),
    SHOP("Shop"),
    LAND("Land");

    companion object {
        fun fromRaw(raw: String?): PropertyType =
            entries.firstOrNull { it.name == raw } ?: APARTMENT
    }
}

enum class UserRole(val label: String, val subtitle: String) {
    SEEKER("Seeker", "Rent or buy"),
    LISTER("Owner", "Rent out or sell"),
    BOTH("Both", "Browse & list");

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: BOTH
    }
}

enum class ListingStatus(val rawValue: String, val label: String) {
    ACTIVE("active", "Active"),
    RENTED("rented", "Rented"),
    SOLD("sold", "Sold");

    companion object {
        fun fromRaw(raw: String?): ListingStatus =
            entries.firstOrNull { it.rawValue == raw } ?: ACTIVE
    }
}

enum class SortOption(val label: String) {
    NEWEST("Newest"),
    PRICE_LOW("Price: Low to High"),
    PRICE_HIGH("Price: High to Low"),
    LARGEST("Largest Area")
}

object AddisLocations {
    val subCities = listOf(
        "Bole",
        "Yeka",
        "Kirkos",
        "Lemi Kura",
        "Nifas Silk-Lafto",
        "Arada",
        "Lideta",
        "Kolfe Keranio",
        "Gulele",
        "Akaki Kality",
        "Addis Ketema"
    )

    val popularNeighborhoods = listOf(
        "Bole Atlas",
        "CMC",
        "Kazanchis",
        "Ayat",
        "Gerji",
        "Old Airport",
        "Sarbet",
        "Megenagna",
        "Summit",
        "Lebu",
        "Jemo",
        "Piassa",
        "Meskel Flower",
        "Bulbula"
    )
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val phoneNumber: String = "",
    val preferredRole: String = UserRole.BOTH.name,
    val defaultSubCity: String = "Bole",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val roleEnum: UserRole get() = UserRole.fromRaw(preferredRole)
}

@Keep
@IgnoreExtraProperties
data class PropertyListing(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val ownerPhone: String = "",
    val ownerEmail: String? = null,
    val title: String = "",
    val description: String = "",
    val purpose: String = ListingPurpose.RENT.name,
    val propertyType: String = PropertyType.APARTMENT.name,
    val subCity: String = "Bole",
    val neighborhood: String = "",
    val address: String = "",
    val priceEtb: Long = 0L,
    val bedrooms: Int = 0,
    val bathrooms: Int = 0,
    val areaSqm: Int = 0,
    val furnished: Boolean = false,
    val parkingAvailable: Boolean = false,
    val listingStatus: String = ListingStatus.ACTIVE.rawValue,
    val photos: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val purposeEnum: ListingPurpose get() = ListingPurpose.fromRaw(purpose)
    val typeEnum: PropertyType get() = PropertyType.fromRaw(propertyType)
    val statusEnum: ListingStatus get() = ListingStatus.fromRaw(listingStatus)
    val displayPrice: String get() = formatEtbPrice(priceEtb, purposeEnum)
}

@Keep
@IgnoreExtraProperties
data class SavedPropertyRef(
    @DocumentId val id: String = "",
    val propertyId: String = "",
    val titleSnapshot: String = "",
    val priceEtbSnapshot: Long = 0L,
    val subCitySnapshot: String = "",
    val purposeSnapshot: String = ListingPurpose.RENT.name,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class JoinedSavedItem(
    val ref: SavedPropertyRef,
    val liveProperty: PropertyListing?
)

data class PropertyFilterState(
    val query: String = "",
    val purpose: ListingPurpose? = null,
    val subCity: String? = null,
    val propertyType: PropertyType? = null,
    val minBedrooms: Int = 0,
    val sortOption: SortOption = SortOption.NEWEST
) {
    val activeExtraFilterCount: Int
        get() = listOfNotNull(
            propertyType,
            minBedrooms.takeIf { it > 0 },
            sortOption.takeIf { it != SortOption.NEWEST }
        ).size

    val hasAnyFilter: Boolean
        get() = query.isNotBlank() || purpose != null || subCity != null ||
            propertyType != null || minBedrooms > 0 || sortOption != SortOption.NEWEST
}

fun formatEtbPrice(priceEtb: Long, purpose: ListingPurpose): String {
    val formatted = NumberFormat.getNumberInstance(Locale.US).format(priceEtb)
    return if (purpose == ListingPurpose.RENT) {
        "ETB $formatted/mo"
    } else {
        "ETB $formatted"
    }
}

fun formatEtbCompact(priceEtb: Long): String {
    return when {
        priceEtb >= 1_000_000L -> String.format(Locale.US, "ETB %.1fM", priceEtb / 1_000_000.0)
        priceEtb >= 1_000L -> String.format(Locale.US, "ETB %,d", priceEtb)
        else -> "ETB $priceEtb"
    }
}

fun formatRelativeDate(timestamp: Timestamp?): String {
    val ts = timestamp ?: return "Just now"
    val diffMs = (System.currentTimeMillis() - ts.toDate().time).coerceAtLeast(0L)
    val minutes = diffMs / 60_000L
    val hours = minutes / 60L
    val days = hours / 24L
    return when {
        minutes < 2L -> "Just now"
        minutes < 60L -> "${minutes}m ago"
        hours < 24L -> "${hours}h ago"
        days < 7L -> "${days}d ago"
        days < 30L -> "${days / 7L}w ago"
        else -> "${days / 30L}mo ago"
    }
}

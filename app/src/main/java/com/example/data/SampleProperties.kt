package com.example.data

import com.example.R
import com.google.firebase.Timestamp
import java.util.Date

object SampleProperties {
    private val nowMs = System.currentTimeMillis()
    private fun hoursAgo(hours: Long) = Timestamp(Date(nowMs - hours * 3_600_000L))

    val items: List<PropertyListing> = listOf(
        PropertyListing(
            id = "sample_bole_2br",
            ownerId = "sample_owner_bole",
            ownerName = "Dawit Bekele",
            ownerPhone = "+251911245678",
            title = "Modern 2BR Apartment near Bole Atlas",
            description = "Sunlit 4th-floor apartment in a quiet compound near Bole Atlas. Includes elevator, standby generator, continuous water tank, open kitchen, balcony view, and 24/7 security guard.",
            purpose = ListingPurpose.RENT.name,
            propertyType = PropertyType.APARTMENT.name,
            subCity = "Bole",
            neighborhood = "Bole Atlas",
            address = "Cameroon Street, Near Edna Mall",
            priceEtb = 55_000L,
            bedrooms = 2,
            bathrooms = 2,
            areaSqm = 118,
            furnished = true,
            parkingAvailable = true,
            listingStatus = ListingStatus.ACTIVE.rawValue,
            createdAt = hoursAgo(3),
            updatedAt = hoursAgo(3)
        ),
        PropertyListing(
            id = "sample_cmc_villa",
            ownerId = "sample_owner_cmc",
            ownerName = "Selamawit Girma",
            ownerPhone = "+251922334455",
            title = "G+1 Contemporary Family Villa in CMC",
            description = "Spacious travertine-clad family villa with landscaped courtyard, garden, modern fitted kitchen, maid’s room, and parking for 3 cars. Walking distance to main CMC road and schools.",
            purpose = ListingPurpose.SALE.name,
            propertyType = PropertyType.VILLA.name,
            subCity = "Lemi Kura",
            neighborhood = "CMC",
            address = "Behind CMC Michael Church",
            priceEtb = 38_500_000L,
            bedrooms = 4,
            bathrooms = 4,
            areaSqm = 320,
            furnished = false,
            parkingAvailable = true,
            listingStatus = ListingStatus.ACTIVE.rawValue,
            createdAt = hoursAgo(9),
            updatedAt = hoursAgo(9)
        ),
        PropertyListing(
            id = "sample_kazanchis_studio",
            ownerId = "sample_owner_kazanchis",
            ownerName = "Yonas Tadesse",
            ownerPhone = "+251933445566",
            title = "Executive Furnished Studio in Kazanchis",
            description = "Clean, move-in ready studio ideal for professionals working near ECA and UN offices. High-speed fiber internet line ready, modern bathroom, balcony, and elevator access.",
            purpose = ListingPurpose.RENT.name,
            propertyType = PropertyType.STUDIO.name,
            subCity = "Kirkos",
            neighborhood = "Kazanchis",
            address = "Near Elilly International Hotel",
            priceEtb = 32_000L,
            bedrooms = 1,
            bathrooms = 1,
            areaSqm = 52,
            furnished = true,
            parkingAvailable = false,
            listingStatus = ListingStatus.ACTIVE.rawValue,
            createdAt = hoursAgo(18),
            updatedAt = hoursAgo(18)
        ),
        PropertyListing(
            id = "sample_ayat_condo",
            ownerId = "sample_owner_ayat",
            ownerName = "Mekdes Alemu",
            ownerPhone = "+251944556677",
            title = "Sunny 3BR Condominium in Ayat",
            description = "Well-maintained 2nd-floor 3-bedroom condominium close to Ayat light rail station. Ceramic tiles, built-in wardrobes, clean kitchen cabinets, and active neighborhood committee.",
            purpose = ListingPurpose.SALE.name,
            propertyType = PropertyType.CONDOMINIUM.name,
            subCity = "Yeka",
            neighborhood = "Ayat",
            address = "Ayat Zone 2, Near LRT Station",
            priceEtb = 8_900_000L,
            bedrooms = 3,
            bathrooms = 2,
            areaSqm = 96,
            furnished = false,
            parkingAvailable = true,
            listingStatus = ListingStatus.ACTIVE.rawValue,
            createdAt = hoursAgo(30),
            updatedAt = hoursAgo(30)
        ),
        PropertyListing(
            id = "sample_sarbet_house",
            ownerId = "sample_owner_sarbet",
            ownerName = "Henok Tesfaye",
            ownerPhone = "+251911889900",
            title = "Garden House for Rent in Sarbet",
            description = "Quiet residential house on a paved street near AU and Old Airport. Generous living room, separate dining area, green front lawn, storage rooms, and secure perimeter wall.",
            purpose = ListingPurpose.RENT.name,
            propertyType = PropertyType.HOUSE.name,
            subCity = "Nifas Silk-Lafto",
            neighborhood = "Sarbet",
            address = "Sarbet Pushkin Square Area",
            priceEtb = 95_000L,
            bedrooms = 4,
            bathrooms = 3,
            areaSqm = 260,
            furnished = false,
            parkingAvailable = true,
            listingStatus = ListingStatus.ACTIVE.rawValue,
            createdAt = hoursAgo(48),
            updatedAt = hoursAgo(48)
        ),
        PropertyListing(
            id = "sample_old_airport_apt",
            ownerId = "sample_owner_lideta",
            ownerName = "Tigist Mengistu",
            ownerPhone = "+251966778899",
            title = "Bright 3BR Terrace Residence in Old Airport",
            description = "Top-quality 3-bedroom apartment offering panoramic views over lush greenery, warm hardwood flooring, large terrace balcony, basement parking, and full backup utilities.",
            purpose = ListingPurpose.SALE.name,
            propertyType = PropertyType.APARTMENT.name,
            subCity = "Lideta",
            neighborhood = "Old Airport",
            address = "Near Bisrate Gabriel",
            priceEtb = 24_000_000L,
            bedrooms = 3,
            bathrooms = 3,
            areaSqm = 168,
            furnished = true,
            parkingAvailable = true,
            listingStatus = ListingStatus.ACTIVE.rawValue,
            createdAt = hoursAgo(72),
            updatedAt = hoursAgo(72)
        )
    )

    fun isSample(propertyId: String): Boolean = propertyId.startsWith("sample_")

    fun drawableForProperty(propertyId: String): Int {
        return when (propertyId) {
            "sample_cmc_villa", "sample_sarbet_house" -> R.drawable.img_sample_villa_1798179234416
            "sample_ayat_condo", "sample_old_airport_apt" -> R.drawable.img_addis_hero_1798177547421
            else -> R.drawable.img_property_placeholder_1798177547964
        }
    }
}

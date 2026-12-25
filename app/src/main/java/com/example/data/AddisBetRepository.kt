package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AddisBetRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in before continuing.")
    }

    fun observeActiveProperties(expectedUserId: String): Flow<List<PropertyListing>> = flow {
        require(expectedUserId.isNotBlank()) { "Authenticated user ID is required." }
        emitAll(
            db.collection(COLLECTION_PROPERTIES)
                .whereEqualTo("listingStatus", ListingStatus.ACTIVE.rawValue)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PropertyListing::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleStreamError(error, expectedUserId, OperationType.LIST, COLLECTION_PROPERTIES)
                    throw error
                }
        )
    }

    fun observeMyProperties(userId: String): Flow<List<PropertyListing>> = flow {
        require(userId.isNotBlank()) { "Authenticated user ID is required." }
        emitAll(
            db.collection(COLLECTION_PROPERTIES)
                .whereEqualTo("ownerId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PropertyListing::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleStreamError(error, userId, OperationType.LIST, COLLECTION_PROPERTIES)
                    throw error
                }
        )
    }

    fun observeSavedPropertyRefs(userId: String): Flow<List<SavedPropertyRef>> = flow {
        require(userId.isNotBlank()) { "Authenticated user ID is required." }
        val path = "$COLLECTION_USERS/$userId/$SUBCOLLECTION_SAVED"
        emitAll(
            db.collection(COLLECTION_USERS)
                .document(userId)
                .collection(SUBCOLLECTION_SAVED)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedPropertyRef::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleStreamError(error, userId, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "Authenticated user ID is required." }
        val path = "$COLLECTION_USERS/$userId"
        emitAll(
            db.collection(COLLECTION_USERS)
                .document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    handleStreamError(error, userId, OperationType.GET, path)
                    throw error
                }
        )
    }

    suspend fun saveUserProfile(
        expectedUserId: String,
        fullName: String,
        phoneNumber: String,
        preferredRole: UserRole,
        defaultSubCity: String,
        existsAlready: Boolean
    ): Result<Unit> {
        val path = "$COLLECTION_USERS/$expectedUserId"
        return try {
            val uid = requireUserId()
            check(uid == expectedUserId) { "Signed-in account changed. Please retry." }
            val cleanName = fullName.trim()
            val cleanPhone = phoneNumber.trim()
            val cleanSubCity = defaultSubCity.trim()
            require(cleanName.length in 1..80) { "Full name must be between 1 and 80 characters." }
            require(cleanPhone.length <= 25) { "Phone number must be 25 characters or fewer." }
            require(cleanSubCity.length <= 60) { "Sub-city name is too long." }

            val docRef = db.collection(COLLECTION_USERS).document(uid)
            val docExists = existsAlready || docRef.get().await().exists()
            if (docExists) {
                docRef.update(
                    mapOf(
                        "fullName" to cleanName,
                        "phoneNumber" to cleanPhone,
                        "preferredRole" to preferredRole.name,
                        "defaultSubCity" to cleanSubCity,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "fullName" to cleanName,
                        "phoneNumber" to cleanPhone,
                        "preferredRole" to preferredRole.name,
                        "defaultSubCity" to cleanSubCity,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existsAlready) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createListing(
        expectedUserId: String,
        listing: PropertyListing
    ): Result<String> {
        var docPath = COLLECTION_PROPERTIES
        return try {
            val uid = requireUserId()
            check(uid == expectedUserId) { "Signed-in account changed. Please retry." }
            validateListingInput(listing)

            val docRef = db.collection(COLLECTION_PROPERTIES).document()
            docPath = docRef.path
            val payload = mapOf(
                "ownerId" to uid,
                "ownerName" to listing.ownerName.trim(),
                "ownerPhone" to listing.ownerPhone.trim(),
                "ownerEmail" to listing.ownerEmail?.trim()?.takeIf { it.isNotEmpty() },
                "title" to listing.title.trim(),
                "description" to listing.description.trim(),
                "purpose" to listing.purposeEnum.name,
                "propertyType" to listing.typeEnum.name,
                "subCity" to listing.subCity.trim(),
                "neighborhood" to listing.neighborhood.trim(),
                "address" to listing.address.trim(),
                "priceEtb" to listing.priceEtb,
                "bedrooms" to listing.bedrooms,
                "bathrooms" to listing.bathrooms,
                "areaSqm" to listing.areaSqm,
                "furnished" to listing.furnished,
                "parkingAvailable" to listing.parkingAvailable,
                "listingStatus" to ListingStatus.ACTIVE.rawValue,
                "photos" to listing.photos.take(ImageEncodingUtils.MAX_PHOTOS),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateListing(
        expectedUserId: String,
        listing: PropertyListing
    ): Result<Unit> {
        val docPath = "$COLLECTION_PROPERTIES/${listing.id}"
        return try {
            val uid = requireUserId()
            check(uid == expectedUserId) { "Signed-in account changed. Please retry." }
            require(listing.id.isNotBlank()) { "Listing ID is required for update." }
            validateListingInput(listing)

            val updates = mapOf<String, Any>(
                "ownerName" to listing.ownerName.trim(),
                "ownerPhone" to listing.ownerPhone.trim(),
                "ownerEmail" to (listing.ownerEmail?.trim() ?: ""),
                "title" to listing.title.trim(),
                "description" to listing.description.trim(),
                "purpose" to listing.purposeEnum.name,
                "propertyType" to listing.typeEnum.name,
                "subCity" to listing.subCity.trim(),
                "neighborhood" to listing.neighborhood.trim(),
                "address" to listing.address.trim(),
                "priceEtb" to listing.priceEtb,
                "bedrooms" to listing.bedrooms,
                "bathrooms" to listing.bathrooms,
                "areaSqm" to listing.areaSqm,
                "furnished" to listing.furnished,
                "parkingAvailable" to listing.parkingAvailable,
                "listingStatus" to listing.statusEnum.rawValue,
                "photos" to listing.photos.take(ImageEncodingUtils.MAX_PHOTOS),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            db.collection(COLLECTION_PROPERTIES)
                .document(listing.id)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateListingStatus(
        expectedUserId: String,
        propertyId: String,
        newStatus: ListingStatus
    ): Result<Unit> {
        val docPath = "$COLLECTION_PROPERTIES/$propertyId"
        return try {
            val uid = requireUserId()
            check(uid == expectedUserId) { "Signed-in account changed. Please retry." }
            require(propertyId.isNotBlank()) { "Property ID cannot be blank." }
            db.collection(COLLECTION_PROPERTIES)
                .document(propertyId)
                .update(
                    mapOf(
                        "listingStatus" to newStatus.rawValue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteListing(
        expectedUserId: String,
        propertyId: String
    ): Result<Unit> {
        val docPath = "$COLLECTION_PROPERTIES/$propertyId"
        return try {
            val uid = requireUserId()
            check(uid == expectedUserId) { "Signed-in account changed. Please retry." }
            require(propertyId.isNotBlank()) { "Property ID cannot be blank." }
            db.collection(COLLECTION_PROPERTIES)
                .document(propertyId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveProperty(
        expectedUserId: String,
        property: PropertyListing
    ): Result<Unit> {
        val docPath = "$COLLECTION_USERS/$expectedUserId/$SUBCOLLECTION_SAVED/${property.id}"
        return try {
            val uid = requireUserId()
            check(uid == expectedUserId) { "Signed-in account changed. Please retry." }
            require(property.id.isNotBlank()) { "Property ID is required." }

            val payload = mapOf(
                "propertyId" to property.id,
                "titleSnapshot" to property.title.take(100),
                "priceEtbSnapshot" to property.priceEtb.coerceIn(0L, 10_000_000_000L),
                "subCitySnapshot" to property.subCity.take(60),
                "purposeSnapshot" to property.purposeEnum.name,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection(COLLECTION_USERS)
                .document(uid)
                .collection(SUBCOLLECTION_SAVED)
                .document(property.id)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun unsaveProperty(
        expectedUserId: String,
        propertyId: String
    ): Result<Unit> {
        val docPath = "$COLLECTION_USERS/$expectedUserId/$SUBCOLLECTION_SAVED/$propertyId"
        return try {
            val uid = requireUserId()
            check(uid == expectedUserId) { "Signed-in account changed. Please retry." }
            require(propertyId.isNotBlank()) { "Property ID is required." }
            db.collection(COLLECTION_USERS)
                .document(uid)
                .collection(SUBCOLLECTION_SAVED)
                .document(propertyId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Permanently deletes the signed-in user's saved list, owned listings, profile doc,
     * and Firebase Auth account (required by Google Play Account Deletion policy).
     */
    suspend fun deleteAccountAndData(expectedUserId: String): Result<Unit> {
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("Please sign in before deleting your account.")
            check(user.uid == expectedUserId) { "Signed-in account changed. Please retry." }

            // Guard against wiping Firestore data only to fail with requires-recent-login
            val lastSignInMs = user.metadata?.lastSignInTimestamp ?: 0L
            val ageMs = System.currentTimeMillis() - lastSignInMs
            if (lastSignInMs > 0L && ageMs > RECENT_LOGIN_WINDOW_MS) {
                return Result.failure(
                    IllegalStateException(
                        "For security, please sign out and sign back in, then tap Delete Account again."
                    )
                )
            }

            // 1. Delete saved property refs
            val savedSnap = db.collection(COLLECTION_USERS)
                .document(user.uid)
                .collection(SUBCOLLECTION_SAVED)
                .get()
                .await()
            savedSnap.documents.forEach { doc ->
                doc.reference.delete().await()
            }

            // 2. Delete user-owned property listings
            val listingsSnap = db.collection(COLLECTION_PROPERTIES)
                .whereEqualTo("ownerId", user.uid)
                .get()
                .await()
            listingsSnap.documents.forEach { doc ->
                doc.reference.delete().await()
            }

            // 3. Delete profile document
            db.collection(COLLECTION_USERS).document(user.uid).delete().await()

            // 4. Delete Firebase Auth account
            user.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: FirebaseAuthRecentLoginRequiredException) {
            Result.failure(
                IllegalStateException(
                    "For security, please sign out and sign back in, then tap Delete Account again."
                )
            )
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "$COLLECTION_USERS/$expectedUserId")
            Result.failure(e)
        }
    }

    private fun validateListingInput(listing: PropertyListing) {
        val title = listing.title.trim()
        val description = listing.description.trim()
        val ownerName = listing.ownerName.trim()
        val ownerPhone = listing.ownerPhone.trim()
        val subCity = listing.subCity.trim()
        val neighborhood = listing.neighborhood.trim()
        val address = listing.address.trim()
        val email = listing.ownerEmail?.trim().orEmpty()

        require(title.length in 3..100) { "Title must be between 3 and 100 characters." }
        require(description.length in 10..1500) { "Description must be between 10 and 1,500 characters." }
        require(ownerName.length in 1..80) { "Contact name is required (max 80 chars)." }
        require(ownerPhone.length in 6..25) { "Enter a valid contact phone number (e.g., +251 911 223 344)." }
        require(email.length <= 120) { "Contact email must be 120 characters or fewer." }
        require(subCity.length in 2..60) { "Please choose an Addis Ababa sub-city." }
        require(neighborhood.length in 2..80) { "Please enter a neighborhood (min 2 chars)." }
        require(address.length in 3..160) { "Please enter an address or landmark (min 3 chars)." }
        require(listing.priceEtb in 1L..10_000_000_000L) { "Price must be a positive ETB amount." }
        require(listing.bedrooms in 0..30) { "Bedrooms must be between 0 and 30." }
        require(listing.bathrooms in 0..30) { "Bathrooms must be between 0 and 30." }
        require(listing.areaSqm in 0..100_000) { "Area must be between 0 and 100,000 m²." }
        require(listing.photos.size <= ImageEncodingUtils.MAX_PHOTOS) { "Maximum 3 photos allowed per listing." }
    }

    private fun handleStreamError(
        error: Throwable,
        expectedUid: String,
        operationType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val toLog = firestoreError ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(toLog, operationType, path)
        }
    }

    companion object {
        const val COLLECTION_USERS = "users"
        const val SUBCOLLECTION_SAVED = "saved"
        const val COLLECTION_PROPERTIES = "properties"
        private const val RECENT_LOGIN_WINDOW_MS = 4 * 60 * 1000L
    }
}

package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AddisBetRepository
import com.example.data.JoinedSavedItem
import com.example.data.ListingPurpose
import com.example.data.ListingStatus
import com.example.data.PropertyFilterState
import com.example.data.PropertyListing
import com.example.data.PropertyType
import com.example.data.SampleProperties
import com.example.data.SavedPropertyRef
import com.example.data.SortOption
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.UserRole
import com.example.data.friendlyFirestoreMessage
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AddisBetViewModel(
    private val repository: AddisBetRepository,
    val currentUserId: String,
    val userEmail: String,
    val userDisplayName: String,
    val userPhoneNumber: String = "",
    initialRegisteredName: String? = null,
    initialRegisteredPhone: String? = null
) : ViewModel() {

    private var savedInitialPhoneProfile = false

    private val _filterState = MutableStateFlow(PropertyFilterState())
    val filterState: StateFlow<PropertyFilterState> = _filterState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    init {
        if (!initialRegisteredName.isNullOrBlank()) {
            saveInitialPhoneProfileIfNeeded(
                name = initialRegisteredName.trim(),
                phone = initialRegisteredPhone?.takeIf { it.isNotBlank() } ?: userPhoneNumber
            )
        }
    }

    private fun saveInitialPhoneProfileIfNeeded(name: String, phone: String) {
        if (savedInitialPhoneProfile) return
        savedInitialPhoneProfile = true
        viewModelScope.launch {
            repository.saveUserProfile(
                expectedUserId = currentUserId,
                fullName = name.take(80),
                phoneNumber = phone.take(25),
                preferredRole = UserRole.BOTH,
                defaultSubCity = "Bole",
                existsAlready = false
            )
        }
    }

    val activePropertiesState: StateFlow<UiState<List<PropertyListing>>> =
        repository.observeActiveProperties(currentUserId)
            .map<List<PropertyListing>, UiState<List<PropertyListing>>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreErrorOrRethrowCancellation(error)
                Log.w(TAG, "Error observing active properties", root)
                emit(UiState.Error(friendlyFirestoreMessage(root, "Could not load listings.")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val myPropertiesState: StateFlow<UiState<List<PropertyListing>>> =
        repository.observeMyProperties(currentUserId)
            .map<List<PropertyListing>, UiState<List<PropertyListing>>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreErrorOrRethrowCancellation(error)
                Log.w(TAG, "Error observing my properties", root)
                emit(UiState.Error(friendlyFirestoreMessage(root, "Could not load your listings.")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val savedRefsState: StateFlow<UiState<List<SavedPropertyRef>>> =
        repository.observeSavedPropertyRefs(currentUserId)
            .map<List<SavedPropertyRef>, UiState<List<SavedPropertyRef>>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreErrorOrRethrowCancellation(error)
                Log.w(TAG, "Error observing saved properties", root)
                emit(UiState.Error(friendlyFirestoreMessage(root, "Could not load saved homes.")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreErrorOrRethrowCancellation(error)
                Log.w(TAG, "Error observing user profile", root)
                emit(UiState.Error(friendlyFirestoreMessage(root, "Could not load profile.")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val savedIds: StateFlow<Set<String>> = savedRefsState
        .map { state ->
            if (state is UiState.Success) state.data.map { it.propertyId }.toSet() else emptySet()
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptySet()
        )

    val filteredPropertiesState: StateFlow<UiState<List<PropertyListing>>> =
        combine(activePropertiesState, _filterState) { propsState, filter ->
            when (propsState) {
                is UiState.Loading -> UiState.Success(applyFilters(SampleProperties.items, filter))
                is UiState.Error -> UiState.Success(applyFilters(SampleProperties.items, filter))
                is UiState.Success -> {
                    val combined = propsState.data + SampleProperties.items
                    UiState.Success(applyFilters(combined, filter))
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Success(SampleProperties.items)
        )

    val joinedSavedState: StateFlow<UiState<List<JoinedSavedItem>>> =
        combine(savedRefsState, activePropertiesState, myPropertiesState) { refsState, activeState, mineState ->
            when (refsState) {
                is UiState.Loading -> UiState.Loading
                is UiState.Error -> refsState
                is UiState.Success -> {
                    val lookup = buildMap<String, PropertyListing> {
                        SampleProperties.items.forEach { put(it.id, it) }
                        if (activeState is UiState.Success) {
                            activeState.data.forEach { put(it.id, it) }
                        }
                        if (mineState is UiState.Success) {
                            mineState.data.forEach { put(it.id, it) }
                        }
                    }
                    val joined = refsState.data.map { ref ->
                        JoinedSavedItem(ref = ref, liveProperty = lookup[ref.propertyId])
                    }
                    UiState.Success(joined)
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    fun updateSearchQuery(query: String) {
        _filterState.update { it.copy(query = query) }
    }

    fun updatePurposeFilter(purpose: ListingPurpose?) {
        _filterState.update { it.copy(purpose = purpose) }
    }

    fun updateSubCityFilter(subCity: String?) {
        _filterState.update { it.copy(subCity = subCity) }
    }

    fun updateExtraFilters(
        propertyType: PropertyType?,
        minBedrooms: Int,
        sortOption: SortOption
    ) {
        _filterState.update {
            it.copy(
                propertyType = propertyType,
                minBedrooms = minBedrooms,
                sortOption = sortOption
            )
        }
    }

    fun clearAllFilters() {
        _filterState.value = PropertyFilterState()
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun toggleSaveProperty(property: PropertyListing) {
        val currentlySaved = savedIds.value.contains(property.id)
        viewModelScope.launch {
            val result = if (currentlySaved) {
                repository.unsaveProperty(currentUserId, property.id)
            } else {
                repository.saveProperty(currentUserId, property)
            }
            result.onSuccess {
                _snackbarMessage.value = if (currentlySaved) {
                    "Removed from Saved"
                } else {
                    "Saved to your list"
                }
            }.onFailure { err ->
                _snackbarMessage.value = friendlyFirestoreMessage(err, "Could not update saved list.")
            }
        }
    }

    fun removeSavedRef(propertyId: String) {
        viewModelScope.launch {
            repository.unsaveProperty(currentUserId, propertyId)
                .onSuccess { _snackbarMessage.value = "Removed from Saved" }
                .onFailure { err ->
                    _snackbarMessage.value = friendlyFirestoreMessage(err, "Could not remove saved item.")
                }
        }
    }

    fun submitListing(
        listing: PropertyListing,
        isEditing: Boolean,
        onComplete: () -> Unit
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result: Result<Unit> = if (isEditing) {
                repository.updateListing(currentUserId, listing)
            } else {
                repository.createListing(currentUserId, listing).map { }
            }
            _isSubmitting.value = false
            result.onSuccess {
                _snackbarMessage.value = if (isEditing) {
                    "Listing updated!"
                } else {
                    "Your property is now live on AddisBet!"
                }
                onComplete()
            }.onFailure { err ->
                _snackbarMessage.value = friendlyFirestoreMessage(err, "Could not save listing.")
            }
        }
    }

    fun updateListingStatus(propertyId: String, newStatus: ListingStatus) {
        viewModelScope.launch {
            repository.updateListingStatus(currentUserId, propertyId, newStatus)
                .onSuccess {
                    _snackbarMessage.value = "Marked as ${newStatus.label}"
                }
                .onFailure { err ->
                    _snackbarMessage.value = friendlyFirestoreMessage(err, "Could not update listing status.")
                }
        }
    }

    fun deleteListing(propertyId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteListing(currentUserId, propertyId)
                .onSuccess {
                    _snackbarMessage.value = "Listing deleted"
                    onDeleted()
                }
                .onFailure { err ->
                    _snackbarMessage.value = friendlyFirestoreMessage(err, "Could not delete listing.")
                }
        }
    }

    fun saveProfile(
        fullName: String,
        phoneNumber: String,
        preferredRole: UserRole,
        defaultSubCity: String
    ) {
        if (_isSubmitting.value) return
        val existingProfile = (userProfileState.value as? UiState.Success)?.data
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.saveUserProfile(
                expectedUserId = currentUserId,
                fullName = fullName,
                phoneNumber = phoneNumber,
                preferredRole = preferredRole,
                defaultSubCity = defaultSubCity,
                existsAlready = existingProfile != null
            ).onSuccess {
                _snackbarMessage.value = "Profile saved"
            }.onFailure { err ->
                _snackbarMessage.value = friendlyFirestoreMessage(err, "Could not save profile.")
            }
            _isSubmitting.value = false
        }
    }

    fun deleteAccount(onDeleted: () -> Unit) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.deleteAccountAndData(currentUserId)
            _isSubmitting.value = false
            result.onSuccess {
                onDeleted()
            }.onFailure { err ->
                _snackbarMessage.value = friendlyFirestoreMessage(
                    err,
                    err.message ?: "Could not delete your account. Please sign out, sign in again, and retry."
                )
            }
        }
    }

    fun findPropertyById(propertyId: String): PropertyListing? {
        val active = (activePropertiesState.value as? UiState.Success)?.data.orEmpty()
        active.firstOrNull { it.id == propertyId }?.let { return it }
        val mine = (myPropertiesState.value as? UiState.Success)?.data.orEmpty()
        mine.firstOrNull { it.id == propertyId }?.let { return it }
        return SampleProperties.items.firstOrNull { it.id == propertyId }
    }

    private fun applyFilters(
        items: List<PropertyListing>,
        filter: PropertyFilterState
    ): List<PropertyListing> {
        val q = filter.query.trim().lowercase()
        val filtered = items.filter { item ->
            val matchesPurpose = filter.purpose == null || item.purposeEnum == filter.purpose
            val matchesSubCity = filter.subCity == null ||
                item.subCity.equals(filter.subCity, ignoreCase = true)
            val matchesType = filter.propertyType == null || item.typeEnum == filter.propertyType
            val matchesBeds = filter.minBedrooms <= 0 || item.bedrooms >= filter.minBedrooms
            val matchesQuery = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.neighborhood.lowercase().contains(q) ||
                item.subCity.lowercase().contains(q) ||
                item.address.lowercase().contains(q) ||
                item.typeEnum.label.lowercase().contains(q) ||
                item.description.lowercase().contains(q)
            matchesPurpose && matchesSubCity && matchesType && matchesBeds && matchesQuery
        }

        return when (filter.sortOption) {
            SortOption.NEWEST -> filtered.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            SortOption.PRICE_LOW -> filtered.sortedBy { it.priceEtb }
            SortOption.PRICE_HIGH -> filtered.sortedByDescending { it.priceEtb }
            SortOption.LARGEST -> filtered.sortedByDescending { it.areaSqm }
        }
    }

    private fun unwrapFirestoreErrorOrRethrowCancellation(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
    }

    companion object {
        private const val TAG = "AddisBetVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }
}

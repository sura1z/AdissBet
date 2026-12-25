package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.data.AddisBetRepository
import com.example.data.PropertyListing
import com.example.data.UiState
import com.example.ui.AddisBetViewModel
import com.example.ui.screens.AddEditListingScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.MyListingsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.PropertyDetailScreen
import com.example.ui.screens.SavedScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.AddisBetTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AddisBetTheme {
                AppContent()
            }
        }
    }
}

private enum class MainTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    EXPLORE(R.string.nav_property, Icons.Rounded.Search, Icons.Outlined.Search, "tab_property"),
    SAVED(R.string.nav_saved, Icons.Rounded.Bookmark, Icons.Outlined.BookmarkBorder, "tab_saved"),
    MY_LISTINGS(R.string.nav_listings, Icons.Rounded.HomeWork, Icons.Outlined.HomeWork, "tab_listings"),
    PROFILE(R.string.nav_profile, Icons.Rounded.Person, Icons.Outlined.PersonOutline, "tab_profile")
}

private sealed interface OverlayRoute {
    data object None : OverlayRoute
    data class Detail(val propertyId: String) : OverlayRoute
    data class AddEdit(val listing: PropertyListing?) : OverlayRoute
}

@Composable
fun AppContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var showSplash by remember { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var pendingRegName by remember { mutableStateOf<String?>(null) }
    var pendingRegPhone by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    AnimatedContent(
        targetState = when {
            showSplash -> "splash"
            currentUser == null -> "auth"
            else -> "main_${currentUser!!.uid}"
        },
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "rootScreenTransition"
    ) { screenState ->
        when {
            screenState == "splash" -> {
                SplashScreen(onFinished = { showSplash = false })
            }

            screenState == "auth" -> {
                AuthScreen(
                    onAuthSuccess = { regName, regPhone ->
                        pendingRegName = regName
                        pendingRegPhone = regPhone
                        currentUser = Firebase.auth.currentUser
                    }
                )
            }

            else -> {
                val user = currentUser ?: return@AnimatedContent
                key(user.uid) {
                    val viewModel: AddisBetViewModel = viewModel(
                        key = user.uid,
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY]) {
                                    "APPLICATION_KEY missing from CreationExtras"
                                }
                                val databaseId = app.getString(R.string.firestore_database_id)
                                val db = FirebaseFirestore.getInstance(databaseId)
                                AddisBetViewModel(
                                    repository = AddisBetRepository(db),
                                    currentUserId = user.uid,
                                    userEmail = user.email.orEmpty(),
                                    userDisplayName = user.displayName.orEmpty(),
                                    userPhoneNumber = user.phoneNumber.orEmpty(),
                                    initialRegisteredName = pendingRegName,
                                    initialRegisteredPhone = pendingRegPhone
                                )
                            }
                        }
                    )
                    AddisBetShell(
                        viewModel = viewModel,
                        onSignOut = {
                            pendingRegName = null
                            pendingRegPhone = null
                            signOutUser(
                                credentialManager = credentialManager,
                                scope = scope,
                                onSignOutComplete = {
                                    currentUser = null
                                }
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AddisBetShell(
    viewModel: AddisBetViewModel,
    onSignOut: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(MainTab.EXPLORE) }
    var overlay by remember { mutableStateOf<OverlayRoute>(OverlayRoute.None) }

    val filteredProperties by viewModel.filteredPropertiesState.collectAsStateWithLifecycle()
    val myPropertiesState by viewModel.myPropertiesState.collectAsStateWithLifecycle()
    val joinedSavedState by viewModel.joinedSavedState.collectAsStateWithLifecycle()
    val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val savedIds by viewModel.savedIds.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    val currentProfile = (userProfileState as? UiState.Success)?.data
    val myListingsCount = (myPropertiesState as? UiState.Success)?.data?.size ?: 0
    val savedCount = (joinedSavedState as? UiState.Success)?.data?.size ?: 0

    when (val currentOverlay = overlay) {
        is OverlayRoute.Detail -> {
            val property = viewModel.findPropertyById(currentOverlay.propertyId)
            if (property != null) {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets(0)
                ) { _ ->
                    PropertyDetailScreen(
                        property = property,
                        isSaved = savedIds.contains(property.id),
                        isOwner = property.ownerId == viewModel.currentUserId,
                        onBack = { overlay = OverlayRoute.None },
                        onToggleSave = { viewModel.toggleSaveProperty(property) },
                        onEdit = { overlay = OverlayRoute.AddEdit(property) },
                        onUpdateStatus = { status ->
                            viewModel.updateListingStatus(property.id, status)
                        },
                        onDelete = {
                            viewModel.deleteListing(property.id) {
                                overlay = OverlayRoute.None
                            }
                        },
                        onShowMessage = viewModel::showMessage
                    )
                }
                return
            } else {
                overlay = OverlayRoute.None
            }
        }

        is OverlayRoute.AddEdit -> {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets(0)
            ) { _ ->
                AddEditListingScreen(
                    existingListing = currentOverlay.listing,
                    userProfile = currentProfile,
                    defaultUserName = viewModel.userDisplayName,
                    defaultUserEmail = viewModel.userEmail,
                    isSubmitting = isSubmitting,
                    onBack = { overlay = OverlayRoute.None },
                    onSubmit = { listing, isEditing ->
                        viewModel.submitListing(listing, isEditing) {
                            overlay = OverlayRoute.None
                            if (!isEditing) selectedTab = MainTab.MY_LISTINGS
                        }
                    },
                    onShowMessage = viewModel::showMessage
                )
            }
            return
        }

        OverlayRoute.None -> Unit
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (selectedTab == MainTab.EXPLORE || selectedTab == MainTab.MY_LISTINGS) {
                    ExtendedFloatingActionButton(
                        onClick = { overlay = OverlayRoute.AddEdit(null) },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null
                            )
                        },
                        text = { Text(stringResource(R.string.action_list_property)) },
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.testTag("fab_list_property")
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxSize()
                    ) {
                        when (selectedTab) {
                            MainTab.EXPLORE -> ExploreScreen(
                                propertiesState = filteredProperties,
                                filterState = filterState,
                                savedIds = savedIds,
                                onSearchChange = viewModel::updateSearchQuery,
                                onPurposeChange = viewModel::updatePurposeFilter,
                                onSubCityChange = viewModel::updateSubCityFilter,
                                onApplyExtraFilters = viewModel::updateExtraFilters,
                                onClearFilters = viewModel::clearAllFilters,
                                onPropertyClick = { property ->
                                    overlay = OverlayRoute.Detail(property.id)
                                },
                                onToggleSave = viewModel::toggleSaveProperty,
                                onCreateListingClick = { overlay = OverlayRoute.AddEdit(null) }
                            )

                            MainTab.SAVED -> SavedScreen(
                                savedState = joinedSavedState,
                                onPropertyClick = { property ->
                                    overlay = OverlayRoute.Detail(property.id)
                                },
                                onRemoveSaved = viewModel::removeSavedRef,
                                onExploreClick = { selectedTab = MainTab.EXPLORE }
                            )

                            MainTab.MY_LISTINGS -> MyListingsScreen(
                                myPropertiesState = myPropertiesState,
                                onCreateClick = { overlay = OverlayRoute.AddEdit(null) },
                                onOpenDetail = { property ->
                                    overlay = OverlayRoute.Detail(property.id)
                                },
                                onEditListing = { property ->
                                    overlay = OverlayRoute.AddEdit(property)
                                },
                                onUpdateStatus = viewModel::updateListingStatus,
                                onDeleteListing = viewModel::deleteListing
                            )

                            MainTab.PROFILE -> ProfileScreen(
                                userEmail = viewModel.userEmail,
                                userPhoneNumber = viewModel.userPhoneNumber,
                                defaultDisplayName = viewModel.userDisplayName,
                                profileState = userProfileState,
                                myListingsCount = myListingsCount,
                                savedCount = savedCount,
                                isSaving = isSubmitting,
                                onSaveProfile = viewModel::saveProfile,
                                onSignOut = onSignOut,
                                onDeleteAccount = {
                                    viewModel.deleteAccount(onDeleted = onSignOut)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AddisLocations
import com.example.data.ImageEncodingUtils
import com.example.data.ListingPurpose
import com.example.data.ListingStatus
import com.example.data.PropertyListing
import com.example.data.PropertyType
import com.example.data.UserProfile
import com.example.ui.components.PropertyPhotoImage
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditListingScreen(
    existingListing: PropertyListing?,
    userProfile: UserProfile?,
    defaultUserName: String,
    defaultUserEmail: String,
    isSubmitting: Boolean,
    onBack: () -> Unit,
    onSubmit: (PropertyListing, Boolean) -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEditing = existingListing != null

    var purpose by remember(existingListing) {
        mutableStateOf(existingListing?.purposeEnum ?: ListingPurpose.RENT)
    }
    var propertyType by remember(existingListing) {
        mutableStateOf(existingListing?.typeEnum ?: PropertyType.APARTMENT)
    }
    var title by remember(existingListing) { mutableStateOf(existingListing?.title ?: "") }
    var description by remember(existingListing) { mutableStateOf(existingListing?.description ?: "") }
    var priceText by remember(existingListing) {
        mutableStateOf(existingListing?.priceEtb?.takeIf { it > 0 }?.toString() ?: "")
    }
    var subCity by remember(existingListing, userProfile) {
        mutableStateOf(existingListing?.subCity ?: userProfile?.defaultSubCity?.ifBlank { "Bole" } ?: "Bole")
    }
    var subCityExpanded by remember { mutableStateOf(false) }
    var neighborhood by remember(existingListing) { mutableStateOf(existingListing?.neighborhood ?: "") }
    var address by remember(existingListing) { mutableStateOf(existingListing?.address ?: "") }
    var bedrooms by remember(existingListing) { mutableIntStateOf(existingListing?.bedrooms ?: 2) }
    var bathrooms by remember(existingListing) { mutableIntStateOf(existingListing?.bathrooms ?: 1) }
    var areaText by remember(existingListing) {
        mutableStateOf(existingListing?.areaSqm?.takeIf { it > 0 }?.toString() ?: "")
    }
    var furnished by remember(existingListing) { mutableStateOf(existingListing?.furnished ?: false) }
    var parkingAvailable by remember(existingListing) {
        mutableStateOf(existingListing?.parkingAvailable ?: false)
    }
    var ownerName by remember(existingListing, userProfile, defaultUserName) {
        mutableStateOf(
            existingListing?.ownerName
                ?: userProfile?.fullName?.ifBlank { defaultUserName }
                ?: defaultUserName
        )
    }
    var ownerPhone by remember(existingListing, userProfile) {
        mutableStateOf(existingListing?.ownerPhone ?: userProfile?.phoneNumber ?: "+251")
    }
    var ownerEmail by remember(existingListing, defaultUserEmail) {
        mutableStateOf(existingListing?.ownerEmail ?: defaultUserEmail)
    }
    val photos = remember(existingListing) {
        mutableStateListOf<String>().apply {
            existingListing?.photos?.forEach { add(it) }
        }
    }

    var isCompressingPhoto by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    // Zero-permission Android Photo Picker (Google Play compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(ImageEncodingUtils.MAX_PHOTOS)
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val remainingSlots = ImageEncodingUtils.MAX_PHOTOS - photos.size
        if (remainingSlots <= 0) {
            onShowMessage("Maximum ${ImageEncodingUtils.MAX_PHOTOS} photos per listing.")
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            isCompressingPhoto = true
            uris.take(remainingSlots).forEach { uri ->
                ImageEncodingUtils.compressUriToBase64(context, uri)
                    .onSuccess { encoded ->
                        if (photos.size < ImageEncodingUtils.MAX_PHOTOS) {
                            photos.add(encoded)
                        }
                    }
                    .onFailure { err ->
                        onShowMessage(err.message ?: "Could not add selected photo.")
                    }
            }
            isCompressingPhoto = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isEditing) "Edit Property" else "List a Property",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("add_edit_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Rent vs Sale Toggle
            SectionCard(title = "Listing Purpose") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ListingPurpose.entries.forEach { option ->
                        val selected = purpose == option
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { purpose = option }
                                .testTag("form_purpose_${option.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Photos (up to 3)
            SectionCard(title = "Photos (${photos.size}/${ImageEncodingUtils.MAX_PHOTOS})") {
                Text(
                    text = "Compressed automatically for free-tier cloud sync.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (photos.size < ImageEncodingUtils.MAX_PHOTOS) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .size(96.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(enabled = !isCompressingPhoto) {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                    .testTag("add_photos_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (isCompressingPhoto) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(26.dp),
                                            strokeWidth = 2.5.dp
                                        )
                                    } else {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(
                                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                                contentDescription = stringResource(R.string.action_add_photos),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "Add",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    itemsIndexed(photos) { index, base64 ->
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(16.dp))
                        ) {
                            PropertyPhotoImage(
                                base64Photo = base64,
                                contentDescription = "Listing photo ${index + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            IconButton(
                                onClick = { photos.removeAt(index) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .testTag("remove_photo_$index")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(24.dp)
                                        .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove photo",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Property Details
            SectionCard(title = "Property Details") {
                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PropertyType.entries.forEach { type ->
                        FilterChip(
                            selected = propertyType == type,
                            onClick = { propertyType = type },
                            label = { Text(type.label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 100) title = it },
                    label = { Text("Headline Title *") },
                    placeholder = { Text("e.g., Sunny 2BR Apartment near Bole Atlas") },
                    supportingText = { Text("${title.length}/100") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("form_title_input")
                )

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { input ->
                        priceText = input.filter { it.isDigit() }.take(11)
                    },
                    label = {
                        Text(
                            if (purpose == ListingPurpose.RENT) {
                                "Monthly Rent (ETB) *"
                            } else {
                                "Sale Price (ETB) *"
                            }
                        )
                    },
                    placeholder = { Text("e.g., 45000") },
                    prefix = { Text("ETB ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("form_price_input")
                )

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 1500) description = it },
                    label = { Text("Description *") },
                    placeholder = { Text("Floor, elevator, generator, water tank, compound security, lease terms…") },
                    supportingText = { Text("${description.length}/1500") },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("form_description_input")
                )
            }

            // Location
            SectionCard(title = "Location in Addis Ababa") {
                ExposedDropdownMenuBox(
                    expanded = subCityExpanded,
                    onExpandedChange = { subCityExpanded = !subCityExpanded }
                ) {
                    OutlinedTextField(
                        value = subCity,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Sub-City *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = subCityExpanded) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                            .testTag("form_subcity_dropdown")
                    )
                    ExposedDropdownMenu(
                        expanded = subCityExpanded,
                        onDismissRequest = { subCityExpanded = false }
                    ) {
                        AddisLocations.subCities.forEach { city ->
                            DropdownMenuItem(
                                text = { Text(city) },
                                onClick = {
                                    subCity = city
                                    subCityExpanded = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = neighborhood,
                    onValueChange = { if (it.length <= 80) neighborhood = it },
                    label = { Text("Neighborhood / Area *") },
                    placeholder = { Text("e.g., CMC, Bole Atlas, Kazanchis, Ayat") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("form_neighborhood_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(AddisLocations.popularNeighborhoods) { _, area ->
                        FilterChip(
                            selected = neighborhood.equals(area, ignoreCase = true),
                            onClick = { neighborhood = area },
                            label = { Text(area) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = address,
                    onValueChange = { if (it.length <= 160) address = it },
                    label = { Text("Street / Landmark Address *") },
                    placeholder = { Text("e.g., Near Edna Mall, Cameroon Street") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("form_address_input")
                )
            }

            // Specs & Amenities
            SectionCard(title = "Size & Amenities") {
                if (propertyType != PropertyType.LAND) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        StepperField(
                            label = "Bedrooms",
                            value = bedrooms,
                            onDecrement = { bedrooms = (bedrooms - 1).coerceAtLeast(0) },
                            onIncrement = { bedrooms = (bedrooms + 1).coerceAtMost(30) },
                            modifier = Modifier.weight(1f)
                        )
                        StepperField(
                            label = "Bathrooms",
                            value = bathrooms,
                            onDecrement = { bathrooms = (bathrooms - 1).coerceAtLeast(0) },
                            onIncrement = { bathrooms = (bathrooms + 1).coerceAtMost(30) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                OutlinedTextField(
                    value = areaText,
                    onValueChange = { input -> areaText = input.filter { it.isDigit() }.take(6) },
                    label = { Text("Area (m²)") },
                    placeholder = { Text("e.g., 120") },
                    suffix = { Text("m²") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("form_area_input")
                )

                Spacer(modifier = Modifier.height(12.dp))
                ToggleRow(
                    title = "Furnished",
                    checked = furnished,
                    onCheckedChange = { furnished = it }
                )
                ToggleRow(
                    title = "Parking Available",
                    checked = parkingAvailable,
                    onCheckedChange = { parkingAvailable = it }
                )
            }

            // Contact Info
            SectionCard(title = "Direct Owner Contact") {
                Text(
                    text = "Visible to signed-in seekers so they can call or message you directly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = ownerName,
                    onValueChange = { if (it.length <= 80) ownerName = it },
                    label = { Text("Contact Name *") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("form_owner_name_input")
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = ownerPhone,
                    onValueChange = { if (it.length <= 25) ownerPhone = it },
                    label = { Text("Phone Number *") },
                    placeholder = { Text("+251 911 223 344") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("form_owner_phone_input")
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = ownerEmail,
                    onValueChange = { if (it.length <= 120) ownerEmail = it },
                    label = { Text("Email (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (validationError != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            Button(
                onClick = {
                    val priceEtb = priceText.toLongOrNull() ?: 0L
                    val areaSqm = areaText.toIntOrNull() ?: 0
                    val error = when {
                        title.trim().length < 3 -> "Please enter a title (at least 3 characters)."
                        priceEtb <= 0L -> "Please enter a valid price in ETB."
                        description.trim().length < 10 -> "Please write a short description (at least 10 characters)."
                        neighborhood.trim().length < 2 -> "Please enter the neighborhood or area."
                        address.trim().length < 3 -> "Please enter a street or landmark address."
                        ownerName.trim().isEmpty() -> "Please enter a contact name."
                        ownerPhone.trim().length < 6 -> "Please enter a valid Ethiopian phone number."
                        else -> null
                    }
                    if (error != null) {
                        validationError = error
                    } else {
                        validationError = null
                        val model = PropertyListing(
                            id = existingListing?.id ?: "",
                            ownerId = existingListing?.ownerId ?: "",
                            ownerName = ownerName.trim(),
                            ownerPhone = ownerPhone.trim(),
                            ownerEmail = ownerEmail.trim().takeIf { it.isNotEmpty() },
                            title = title.trim(),
                            description = description.trim(),
                            purpose = purpose.name,
                            propertyType = propertyType.name,
                            subCity = subCity.trim(),
                            neighborhood = neighborhood.trim(),
                            address = address.trim(),
                            priceEtb = priceEtb,
                            bedrooms = if (propertyType == PropertyType.LAND) 0 else bedrooms,
                            bathrooms = if (propertyType == PropertyType.LAND) 0 else bathrooms,
                            areaSqm = areaSqm.coerceIn(0, 100_000),
                            furnished = furnished,
                            parkingAvailable = parkingAvailable,
                            listingStatus = existingListing?.listingStatus ?: ListingStatus.ACTIVE.rawValue,
                            photos = photos.toList()
                        )
                        onSubmit(model, isEditing)
                    }
                },
                enabled = !isSubmitting && !isCompressingPhoto,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("submit_listing_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Saving…")
                } else {
                    Text(
                        text = stringResource(
                            if (isEditing) R.string.action_save_changes else R.string.action_publish
                        ),
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun StepperField(
    label: String,
    value: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                IconButton(onClick = onDecrement) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "Decrease $label"
                    )
                }
                Text(
                    text = "$value",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
                IconButton(onClick = onIncrement) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Increase $label"
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun PrivacyPolicyDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Privacy Policy & Terms",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                PolicySection(
                    heading = "1. What AddisBet Collects",
                    body = "To connect landlords, sellers, tenants, and buyers in Addis Ababa, AddisBet collects your sign-in phone number (or Google email if chosen), display name, preferred sub-city, saved properties, and any property listings, contact details, and photos you choose to publish."
                )
                PolicySection(
                    heading = "2. How Your Data Is Used",
                    body = "Your profile and saved list are private to your account. When you publish a property listing, its details, photos, and contact phone/email are shown to signed-in AddisBet users so seekers can call, SMS, or email you directly. AddisBet does not sell your data or run third-party ad trackers."
                )
                PolicySection(
                    heading = "3. Storage & Security",
                    body = "Account sign-in and listings are securely powered by Google Firebase Authentication and Cloud Firestore with owner-only write rules."
                )
                PolicySection(
                    heading = "4. Delete Your Account Anytime",
                    body = "You can permanently delete your AddisBet profile, saved list, published listings, and sign-in account directly from Profile → Delete Account."
                )
                PolicySection(
                    heading = "5. Listing Responsibility",
                    body = "Always verify property ownership, legal documents, and lease terms in person before transferring any deposit or payment. AddisBet is a direct connection platform and does not broker payments."
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun PolicySection(heading: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = heading,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

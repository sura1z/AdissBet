# AddisBet — Google Play Store Launch Checklist

## 1. Play Store Listing Details
- **App Name (8 / 30 chars):** `AddisBet`
- **Primary Category:** `House & Home`
- **Tags:** Real Estate, Housing, Rentals, Ethiopia
- **Short Description (78 / 80 chars):**
  `Find apartments, houses & land to rent or buy across Addis Ababa directly.`
- **Full Description:**
  AddisBet connects landlords and sellers directly with tenants and buyers in Addis Ababa.
  - Browse apartments, houses, villas, condominiums, studios, offices, shops, and land across all 11 Addis Ababa sub-cities.
  - Filter by For Rent / For Sale, sub-city, neighborhood, property type, bedrooms, and price.
  - Post properties with up to 3 compressed photos, ETB pricing, amenities, and landmark addresses.
  - Save favorite homes in one tap and call, SMS, or email owners directly—no middlemen.
- **Contact Email:** `surafeltesfaw89@gmail.com`
- **Privacy Policy URL:** Host `PRIVACY_POLICY.md` publicly (e.g., GitHub Pages or Google Sites) and paste the HTTPS link into Play Console → App content → Privacy policy.

---

## 2. Turning On Real SMS OTP (Production)
Why no SMS arrived during testing: Firebase **Test Phone Numbers** intentionally skip sending real SMS and accept your fixed PIN (`123456`). For live SMS delivery to real Ethiopian phones:
1. Open Firebase Console (`gen-lang-client-0068923714`) → **Authentication → Sign-in method → Phone**.
2. **Remove** your real phone number from **Phone numbers for testing** and click **Save**.
3. Under **Authentication → Settings → SMS region policy**, confirm **Ethiopia (+251)** is **Allowed**.
4. Upgrade Firebase project **`gen-lang-client-0068923714`** from Spark to **Blaze (pay-as-you-go)** (set a billing budget alert, e.g., $5/month).
5. In **Project settings → General → Your apps → `com.aistudio.addisbet.mkrvtp`**:
   - Add your **release keystore SHA-1 & SHA-256**.
   - After creating your Google Play listing, copy the **App signing key certificate SHA-1 & SHA-256** from Play Console (**Setup → App integrity**) and add them to Firebase as well.
6. Note: In release builds (`BuildConfig.DEBUG == false`), the debug **Test Number Mode** switch is automatically hidden and disabled.

---

## 3. Google Play Data Safety Form Answers
- **Does your app collect or share user data?** Yes (collects; does **not** share for ads).
- **Is data encrypted in transit?** Yes (HTTPS / TLS via Firebase).
- **Do you provide account deletion?** Yes — in-app via **Profile → Delete Account & Data** (and by email request).
- **Data types collected (App functionality only, required for core use):**
  - Personal info: Name, Email address (optional), Phone number, User IDs
  - Photos & videos: Property photos voluntarily uploaded by listers (up to 3 per listing)
  - User-generated content: Property listings and saved references

---

## 4. Required Play Console Assets & Setup
- **App Icon:** `512×512` PNG (export from AddisBet emerald logo)
- **Feature Graphic:** `1024×500` PNG
- **Phone Screenshots:** 2–8 screenshots (`Property` feed, `Property Detail`, `List Property`, `Saved`, `Profile`)
- **Signed App Bundle (`.aab`):** Export/build release AAB using your upload keystore (`com.aistudio.addisbet.mkrvtp`), keep `versionCode = 1`, `versionName = "1.0"`.
- **Content Rating:** Complete IARC questionnaire (Real estate / marketplace, no violence/gambling).
- **Target Audience:** 18+.
- **Testing Track:** Upload to Internal/Closed testing first (personal Play Developer accounts created after Nov 2023 require 12 testers opted in for 14 days before production access).

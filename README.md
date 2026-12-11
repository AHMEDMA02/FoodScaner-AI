# FoodScaner AI

**FoodScaner AI** is a privacy-first, multilingual Android nutrition and fitness tracking application built with Kotlin, Jetpack Compose, Material Design 3, Room, CameraX, and Google ML Kit.

## Key Features

1. **BYOK Multimodal AI Recognition (Google Gemini & NVIDIA Nemotron)**
   - First-launch AI configuration wizard & dedicated **AI Settings** screen.
   - **Provider A (Google Gemini)**: Default `gemini-2.5-flash`, editable model identifier, portal `https://aistudio.google.com/api-keys`.
   - **Provider B (NVIDIA Nemotron)**: Default `nvidia/nemotron-3.5-super-vl-120b-a12b`, endpoint `https://integrate.api.nvidia.com/v1`, portal `https://build.nvidia.com/nvidia/nemotron-3.5-super-vl-120b-a12b`.
   - Live connection + multimodal image support testing before saving, single-hop automatic fallback on availability/quota errors, and explicit provider attribution.
   - **Device-Only Key Security**: Keys are encrypted using Android Keystore AES-256-GCM (`SecureCredentialStore`), excluded from Android backups (`backup_rules.xml` & `data_extraction_rules.xml`), never logged, and never included in JSON/CSV exports.

2. **Real-Time Packaged Food Barcode Scanner**
   - Uses **CameraX** + **ML Kit Barcode Scanning** (`EAN-13`, `EAN-8`, `UPC-A`, `UPC-E`, `Code-128`, `Code-39`) with torch toggle and manual barcode entry fallback.
   - Looks up product nutrition via **Open Food Facts API v2** (`/api/v2/product/{code}.json`), parses calories, protein, carbs, total & saturated fat, fiber, sugar, and sodium, and pre-populates the editable Meal Review sheet with live gram scaling.

3. **Photo & Natural-Language Meal Analysis**
   - Capture photos via camera or zero-permission Android Photo Picker (`PickVisualMedia`), preview with crop presets and 90° rotation, and analyze individual meal components.
   - Natural-language meal parsing converts descriptions like *"2 boiled eggs, 100g bread, and 1 banana"* into editable items.
   - Ambiguous photos prompt the user for clarification rather than inventing ingredients; AI meals are never auto-saved without user confirmation.

4. **Science-Based Nutrition Targets & Progress**
   - Calculates BMR using **Mifflin-St Jeor** and TDEE using five activity levels.
   - Supports **Bulking**, **Cutting**, **Maintenance**, and **Custom** goals with editable calorie and macro targets.
   - Tracks daily nutrition dashboard, daily/weekly/monthly reports, historical date inspection, favorite meals, and weight progress charts.

5. **Multilingual & Adaptive UX**
   - Complete localization in **English**, **French**, and **Arabic** (with live RTL layout switching).
   - Light, Dark, and System themes, plus adaptive `NavigationBar` / `NavigationRail` layouts.

## Building Locally & in Cloud

- **Local Build & Tests**:
  ```bash
  ./gradlew :app:testDebugUnitTest
  ./gradlew :app:assembleDebug
  ```
- **Codemagic CI/CD**: See `codemagic.yaml` in the project root.

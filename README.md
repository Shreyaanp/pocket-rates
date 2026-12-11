# Pocket Rates

Pocket Rates converts Indian rupees (INR), Chinese yuan (CNY), and US dollars (USD) in any direction. It fetches daily reference rates from Frankfurter over HTTPS, displays their date, and saves the latest successful update for offline use. Enter amounts directly and use **Swap currencies** to reverse the direction.

## Build with GitHub Actions

Put the contents of this directory at the root of a GitHub repository, including the hidden `.github` directory. Push a commit or start **Actions → Build Android APK → Run workflow**. Download **Pocket-Rates-APK** from the completed run's artifacts, unzip it, and open `app-debug.apk` on your phone. Android may ask you to allow app installation from the app that opens the file. This workflow builds a debug-signed APK for sideloading.

## Use on a OnePlus 13

Open Pocket Rates normally, then open Recent Apps and look for **Floating window** in the app card menu. If your OxygenOS version offers launching apps from **Smart Sidebar**, you can also try adding Pocket Rates there. Labels and availability depend on your OxygenOS build. Pocket Rates declares Android resizable activity support and also works full-screen. The app does not request overlay or screen-reading permissions.

The first cross-currency conversion needs a successful rate download. After that, the saved rate date is shown when a refresh fails. Reference rates are indicative and can differ from the rates offered by your bank or card.

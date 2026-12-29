# MrAarif Store iOS — IPA Build (naye features + Audio Dubbed)

Ye wahi existing MrAarif Store iPhone app (SwiftUI) hai, naya/lookalike
app nahi banana. Android naye version (v7.9.11) ke barabar features:
Rumble/Dailymotion in-app player (sirf app controls, platform UI nahi),
force update, Prompts & Skills in-app, aur Audio Dubbed feature.

## Version
- Marketing version: 7.9.11 (Android APK se match)
- Build: 44
- Bundle ID: com.mraarif.store.supabase
- Display name: MrAarif Store
- Deployment target: iOS 16.0
- Signing: OFF (CODE_SIGNING_ALLOWED=NO) — unsigned IPA banana hai,
  Sideloadly/AltStore se Apple ID sign hoga (free ID ~7 din refresh)

## Audio Dubbed feature (is build me naya)
- Player gear menu: Quality, Playback speed, unke niche "Audio Dubbed"
  (sirf episode me dubbed track ho tab dikhta hai)
- Original audio ka title "Hindi", baaki titles admin ke diye hue
- Admin > Manage Episodes > Add/Edit Episode ke niche
  "Audio Dubbed Tracks": Add Track, title + audio direct link, remove
- Data Supabase episode JSON me `dubbedTracks: [{title,url}]`
  (Android jaisa hi shape, same backend)
- Track switch timeline sync, pause/seek/buffering/end par audio sync,
  PiP/back par track preserve, sirf current episode ka audio
- USA Full Course Episode 1 par English fallback track pehle se hai

## Build steps (Mac / GitHub Actions macOS)
```bash
brew install xcodegen
# App icon: AppIcon-1024.png ko Assets.xcassets/AppIcon.appiconset/ me rakho
# (repo me binary na jaye to AppIcon-1024.png.b64 decode karke banao:
#  base64 -d AppIcon-1024.png.b64 > Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png)
xcodegen generate
xcodebuild -project MrAarifStore.xcodeproj -scheme MrAarifStore \
  -configuration Release -sdk iphoneos \
  -derivedDataPath build CODE_SIGNING_ALLOWED=NO build
# Unsigned IPA:
mkdir -p Payload
cp -R build/Build/Products/Release-iphoneos/MrAarifStore.app Payload/
zip -r MrAarifStore.ipa Payload
```
Info.plist XcodeGen project.yml se generate hota hai, alag se mat banao.
Compile error aaye to error log bhej dena, app dobara mat banana.

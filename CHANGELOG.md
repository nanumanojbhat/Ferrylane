# Changelog

## 3.0

- The update prompt shows the start of the new version's SHA-256, and only follows download links on the project page
- A room accepts at most 2 GB of guest uploads per session
- Each guest can heart a photo once
- Files served to browsers carry a sandbox policy
- The hotspot no longer holds a Wi-Fi lock it cannot use
- The phone's own Wi-Fi network is preferred when it has more than one

## 2.9

- Fixed: a guest could hold the phone's server busy by sending a request very slowly. Slow uploads and messages are now cut off
- Fixed: a bad file name in an upload no longer drops the connection
- Fixed: Save to Photos on the iPhone cancels leftover downloads when a fast download fails, and no longer repeats the speed check
- The iPhone page backs off when the phone is unreachable and announces notices to VoiceOver
- Stop sharing asks first while a transfer is running
- Room switch, Wi-Fi lost notice and QR descriptions now stay correct
- Permission denied now offers a button to open settings
- Hotspot: handles WPA3, times out after 25 seconds with a clear message, shows the second code after 20 seconds if the join is not detected
- The sharing notification appears at once

## 2.8

- Fixed: "Show the first code again" no longer jumps back to step 2 on its own
- Fixed: the same-Wi-Fi hint no longer shows when sharing over your own hotspot
- Fixed: the code panel refreshes when the network or band changes
- Slow-link tip no longer assumes which network you are on

## 2.7

- The iPhone page measures the link when it connects, shows the speed, and suggests the hotspot when the link is slow
- Preparing a large file for Save now uses four parallel lanes and checks the bytes match

## 2.6

- The two start buttons are now choice cards that say in plain words which one to pick
- Hotspot sharing is a two-step guide: connect the iPhone, then open the files page; it moves on by itself when it sees the iPhone join, or with one tap
- Android 16 and newer ask for a 5 GHz hotspot, with an automatic fallback
- Larger socket buffers and no send delay

## 2.5

- The start screen now asks a plain question: is the iPhone on the same Wi-Fi as this phone? Yes starts Wi-Fi sharing, No starts the hotspot

## 2.4

- Wi-Fi code now says the iPhone must be on the same Wi-Fi, with a one-tap switch to the hotspot
- Hotspot step text no longer says to open tab 2; the next code appears by itself
- The iPhone page explains what to do when it cannot reach the phone

## 2.3

- The start buttons follow the phone: on Wi-Fi it asks if the iPhone is on the same Wi-Fi, off Wi-Fi it offers the hotspot first

## 2.2

- The send screen mentions tap-to-share (NFC) only on phones that have it

## 2.1

- Motion photos play on the iPhone, and the motion can be saved as a video
- Contact and calendar files open with Add to Contacts and Add to Calendar
- Photo viewer shows each picture's size in pixels
- Room mode: everyone who scans the code can add and get files
- In a room, Android guests can get the app straight from the host phone
- Extras in a room: big screen, hearts, photo dare, sign the wall, collage, keepsake

## 2.0

- Source code opened under the MIT licence
- Steadier transfers: stuck connections, Wi-Fi changes, full storage and long file names
- Clearer screens on small phones, large text and landscape
- Share shortcut in the Android share menu
- Better page on the iPhone side: retries, progress and long lists
- Permissions asked once on first launch
- Terms, privacy and licences screen

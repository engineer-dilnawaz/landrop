# Join other LANDrop computers — design

## Why
At the office, two laptops on the same Wi-Fi both ran LANDrop, but each was its own separate LANDrop, so a friend couldn't send a file to the user's laptop and they fell back to AirDrop (which doesn't help Mac ↔ Windows). Phones already work there by scanning a QR code, so the Wi-Fi lets devices reach each other; laptops just had no way to find each other.

## Goal
A LANDrop computer finds the other LANDrop computers on the same Wi-Fi and joins one with a single click, with no QR code.

Non-goals: merging two LANDrops into one chat, joining automatically, moving history between computers, finding LANDrops on a non-default port.

## Approaches
- **A. One-tap join (picked).** List other LANDrop computers; clicking one opens that computer's LANDrop as a guest, exactly as a phone does after scanning. Smallest change, reuses the proven guest path, works Mac ↔ Windows and with older LANDrop versions on the other side (their computer serves its own app).
- B. Merge into one LANDrop (one computer becomes host for all). Rejected: everyone drops when that computer sleeps, and whose history wins is unsolved.
- C. Linked LANDrops (hosts relay to each other). Rejected: keeping two histories in sync is large and error-prone.

The user chose A after it was explained as "LANDrop finds the other laptops and lets you connect with one click".

## Design
- **Find (server).** After the existing Wi-Fi scan (`scanNetwork`), the host calls `GET /api/v1/health` on port 4545 of each device found, giving each about 1 second, all at once. A device that answers `ok` is a LANDrop computer; its `host` field (computer name, trailing `.local` dropped) is its name. `NetworkDevice` gains an optional `landrop: { name, url }`. Worst case the scan takes about 1 second longer; the list keeps its spinner until then.
- **Show (web, Devices tab).** A new group **"Other LANDrop computers"** between "On LANDrop" and "Not on LANDrop", each row: computer name, address, **Join**. These devices no longer appear under "Not on LANDrop".
- **Join.** Clicking opens the other computer's address with `window.open`. In the Mac/Windows app, the chat window's open handler opens a LANDrop address on the local network (private IPv4, http) in a new app window instead of the default browser; that window gets no preload, like any guest. On a phone it opens a new browser tab.
- **Your own LANDrop** stays open in its own window; nothing is replaced.

## Constraints
Flat UI (no borders/shadows), text contrast ≥ 4.5:1 in both themes, no freezes. Only LAN addresses may open in-app; anything else still goes to the default browser.

## Left to the builder
Exact timeout, row styling within the existing list pattern, test layout.

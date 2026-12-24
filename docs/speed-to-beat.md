# The numbers to beat

Researched 2026-12-21.

## The race that counts: 2026-12-23, 20:50 to 21:46

Eight other apps at their quickest settings (table "Each rival at its quickest"), 8 visits per app in turns, every second round backwards. LightSpeed is `aa16c1c436eb`
with its experimental interface on, the Pixel 7 held upright, the 2017 laptop awake and in use a minute before, one home Wi-Fi. Middle (lowest to highest), ms.
Openings and returns are n = 8 per app, taps n = 80, letters n = 48, drags n = 32, smoothness as given.

| App | Opening, from the phone being told to open the app | Back after 4 s away | Tap to changed picture | Letter | Drag | New pictures a second of 60 |
|---|---|---|---|---|---|---|
| **LightSpeed** | **251** (220 to 598) | **112** (88 to 116) | **59** (40 to 79) | **58** (42 to 74) | **80** (66 to 99) | **60.0** (59.1 to 60.3, n = 7) |
| Nightjar + Rubylight | 1707 (1574 to 1855) | 2215 (2156 to 2437) | 74 (57 to 97, n = 74) | 77 (54 to 183) | 87 (68 to 119) | not measured |
| Moonlight + Sunshine | 1588 (1568 to 1862) | 1245 (1170 to 1529) | 97 (75 to 267) | 82 (62 to 102) | 116 (82 to 132) | 52.3 (51.1 to 54.6, n = 6) |
| AVNC + TightVNC | 885 (852 to 918) | 248 (224 to 287) | 356 (325 to 387) | 115 (86 to 138) | not measured | 19.2 (16.4 to 26.8, n = 7) |
| RustDesk | 1156 (994 to 1289) | 230 (221 to 253) | not measured | 167 (135 to 328) | not measured | 22.0 (12.8 to 27.8, n = 8) |
| AnyDesk | 3641 (3449 to 4742) | 358 (315 to 386) | 583 (546 to 998) | 133 (100 to 259) | not measured | 59.9 (55.5 to 60.3, n = 7) |
| CrossDesk | 2452 (2131 to 2929) | 167 (157 to 190) | 102 (74 to 292) | 91 (74 to 434) | 100 (77 to 983) | 44.9 (7.4 to 54.5, n = 6) |
| Steam Link | 8398 (7822 to 8870) | 226 (210 to 351) | 104 (70 to 352) | 106 (70 to 189) | 133 (114 to 219) | 54.1 (48.9 to 55.9, n = 6) |
| Parsec | 2815 (2127 to 3134) | 620 (322 to 907) | 106 (80 to 142) | 95 (72 to 184) | not measured | 54.0 (51.1 to 59.3, n = 6) |

Compared by whole visits (exact rank test, corrected for all 49 things compared; checked a second time by an agent told to disprove it), LightSpeed is ahead of every app at
opening, coming back, taps and letters, wherever the app could be measured (p < 0.01 each). Drags: ahead of Moonlight, CrossDesk and Steam Link; against Nightjar only just (p = 0.04, n = 8 visits
each, and gone without one of two visits), so that was raced again, below. **Not a win:** smoothness against AnyDesk, a tie at the 60 pictures a second the laptop's screen makes.
**What it needs:** the experimental interface, which is off in a new installation: opening straight to the desktop, the kept connection and drawing straight onto the screen are part of it.
**Not measured:** taps in RustDesk (they never click on this PC), drags in TightVNC, RustDesk, AnyDesk and Parsec (the window saw none, or the picture changed without the PC),
smoothness of Nightjar with its front buffer (a copy of the screen doesn't show it; without it: a tie, below). Our slowest opening, 598 ms, was quicker than the quickest of any other app (852).
`python tools/race_page.py "2026-12-23 20:50" -o page.html` draws it with every single measurement.

**The same evening, to close its gaps** (same phone, laptop, settings and `aa16c1c436eb`; middles):

| When | What | LightSpeed | Others |
|---|---|---|---|
| 22:28 to 22:40 | Nightjar again, upright, 9 visits each | Opening 217 ms (n = 9), back 110 (n = 9), tap 58 (n = 90), letter 56 (n = 54), **drag 79 (n = 36)** | 1716, 2328 (n = 9 each), 74 (n = 85, 5 lost), 74 (n = 54), **86 (n = 36)**. Won on all five. Drags of both upright races together, by visits: 81 (n = 17) against 86 (n = 17), p < 0.001 |
| 22:41 to 22:45 | Nightjar with its front buffer off, so its smoothness can be counted | 60.2 pictures a second (n = 4) | 59.9 (n = 4): **a tie** |
| 22:01 to 22:20 | The phone held sideways all the time, so nobody loses time turning it, 7 visits each | Opening 300 ms, back 108 (n = 7 each), tap 62 (n = 70), letter 64 (n = 42), drag 86 (n = 28) | Won on all five against Moonlight and Steam Link. Nightjar: won at opening (1987) and coming back (2425); its taps, letters and drags were slower too, but too few visits to prove it there. My uploads kept the laptop busy in some visits, so no word on smoothness. Steam Link missed 2 returns because the script didn't wait for it (fixed) |
| 23:18 to 23:37, app `bfbd083` | Remio, "Ultra", direct touch, 7 visits each | Opening 244 ms (214 to 326), back 106 (98 to 142, n = 7 each), tap 58 (36 to 665, n = 70), 60.0 pictures a second (n = 6) | 3603 (3545 to 3669), 159 (153 to 215, n = 7 each), 95 (80 to 127, n = 70), 33.6 (n = 6). **Won on all four, p < 0.02 corrected.** Letters: 58 (n = 42) against 89 (73 to 107, n = 18) in one later visit, so not in turns. Its drags mostly scroll: not compared. One of our 70 taps took 665 ms, cause not known. Two things may slow Remio's opening: it couldn't reach its makers' server, and its pretend screen was missing |
| 22:50 | Coming back after **15 s**, 8 each | 178 ms (144 to 206) | **CrossDesk 162 (150 to 181): quicker.** VNC 490 (401 to 503), RustDesk 7037 (202 to 7156) |
| 23:43 to 23:53, app and PC program `94a3e5f`: the kept connection now rests instead of ending | The same again, 2 rounds of 4 returns, the second backwards | **137 ms** (113 to 166) | CrossDesk 166 (151 to 182, p = 0.015), Remio 177 (157 to 226, p < 0.001). **Won.** Exact rank test between single returns |
| 21:59 | Coming back with the phone sideways | 113 ms (100 to 169, n = 6) | Parsec 576 (191 to 652, n = 6): turning the phone is not why it is slower |

## Races we ran ourselves

Same phone (Pixel 7), same PC (the 2017 laptop, i7-8550U), same Wi-Fi, in turns, each app with the picture settings its row names, timed from the phone's own
screen by `tools/race.py`. `tools/race_chart.py` draws them with every single measurement and its n. This is the evidence for "fastest"; the published numbers below are only a guide to who to race.

| Date | Measure | LightSpeed | Rival | Rival's versions and settings |
|---|---|---|---|---|
| 2026-12-22 | Tap to live desktop | **304 ms** median, worst 377, 10 of 10 | 1216 median, best 1087, worst 1537, 10 of 10 | Moonlight 12.2, Sunshine 2026.914.233613, 1080p, 90/s, 49.5 Mbps (ours 49), H.264. Timed from its last of three taps ("Resume Session"), with its session already running |
| 2026-12-22 | Tap to changed picture | **72.9 ms** median, slowest tenth over 85, worst 118, 90 taps | 96.9 median, slowest tenth over 107, worst 124, 90 taps | same |
| 2026-12-22 | Tap to live desktop | **241 ms** median, worst 433, 10 of 10. From the finger landing 294 | VNC: 447 median, best 425, worst 666, 10 of 10 | AVNC with TightVNC 2.8.91. A newer LightSpeed than above |
| 2026-12-22, 06:30-06:44 | Tap to live desktop, all five in one sitting | **241 ms** median, 222 to 318, 10 of 10 | VNC 455 (440 to 523). RustDesk 574 (453 to 849). Moonlight 1229 (1190 to 1397). Chrome Remote Desktop 4672 (3601 to 5545). 10 of 10 each | As above, and RustDesk 1.5.5 by home address, Chrome Remote Desktop with its PIN remembered. The background colour changed before every connection. Our slowest beat every rival's fastest |
| 2026-12-22, 07:21-07:31, `race.py all`, 5 rounds | App icon to live desktop, every tap counted | **378 ms** median, 334 to 447 | VNC 917 (881 to 977). RustDesk 1145 (1129 to 1328). Moonlight 4348 (4309 to 4797). Chrome Remote Desktop 4763 (4661 to 5634) | RustDesk now set to "Optimize reaction time". The phone does the taps itself, faster than a person. About 1.8 s of Moonlight's time is Google Play services covering it: it is declared a game, and so were we (fixed since) |
| same | Back to the app after 4 s in another | 234 ms median, 210 to 278 | RustDesk 250 (237 to 271). VNC 273 (268 to 274). Chrome Remote Desktop 347 (331 to 364). Moonlight 1859 (1842 to 1913) | **Not a win over RustDesk**: 7% by the median, but the runs overlap |
| same | Tap to changed picture, 50 taps each | **74.8 ms** median, 61 to 112, 45 of 50: the first tap of every visit was lost (fixed since) | Moonlight 97.6 (69 to 146). Chrome Remote Desktop 139 (101 to 237). VNC 391 (335 to 481). RustDesk not measured: its clicks never reached this PC, in any mode; typing did | |
| same | Smoothness: pictures a second out of the PC's 60, longest freeze in 3 s | 50.9, 50 ms | **Moonlight 50.2, 95 ms: a tie.** VNC 23.3, 184 ms. Chrome Remote Desktop 20.9, 92 ms. RustDesk 19.0, 168 ms | Looked at 65 to 110 times a second, so near 60 some pictures are missed by the measuring, for every app |
| 2026-12-22, 08:59-09:13, `race.py all`, 5 rounds, now with AnyDesk | App icon to live desktop, every tap counted | **283 ms** median, 268 to 315 | VNC 947 (872 to 1023). RustDesk 1340 (1147 to 1510). AnyDesk 3923 (3388 to 4564). Moonlight 4308 (4251 to 5955). Chrome Remote Desktop 5210 (4692 to 5905) | AnyDesk 9.8.6 on the PC, 9.1.0 on the phone, no account, password remembered, best performance, direct touch. LightSpeed `1906ea0` |
| same | Back to the app after 4 s in another | **188 ms** median, 165 to 192 | RustDesk 253 (241 to 257). VNC 274 (262 to 283). Chrome Remote Desktop 345 (317 to 370). AnyDesk 367 (352 to 390). Moonlight 1942 (1868 to 2310) | Counted from the start of the look that saw the picture, about 8 ms in our favour; from the middle since then |
| same | Tap to changed picture, 50 taps each | **77.8 ms** median, 58 to 118 | Moonlight 94.6 (50 to 120). Chrome Remote Desktop 140 (102 to 260). VNC 374 (327 to 515). AnyDesk 598 (554 to 714). RustDesk not measured, as before | A screenshot of ours fell into Moonlight's second visit (103 ms); without it Moonlight is at about 93 |
| same | Smoothness: pictures a second out of the PC's 60, longest wait between two, middle of 5 counts of 3 s | 56.3, 66 ms, worst 300 | **AnyDesk 60.5, 44 ms, worst 200: AnyDesk wins.** Moonlight 54.8, 44 ms, worst 58: a tie. VNC 20.9. RustDesk 21.1. Chrome Remote Desktop 21.1 | By Android's own record of pictures shown |
| 2026-12-22, 09:15, `race.py connect`, 5 each | Tap on the PC to live desktop | **202 ms** median, 182 to 226 | AnyDesk 2804 (2465 to 3624) | As above |
| 2026-12-22, 09:42-09:55, after the fix for skipped pictures | Smoothness, Android's record alone, counts of 8 s | 58.9 (55.8 to 60.0, 6 counts) in turns with Moonlight; 59.3 (59.2 to 60.0, 6 counts) in turns with AnyDesk, after 7 s to settle | Moonlight 54.0 (52.5 to 55.2): **won by 9%**. AnyDesk 59.1 (56.7 to 60.1, 5 counts): **a tie**, both at the 60 the PC makes | AnyDesk counted 2 s after connecting is worse (57.8, waits of 250 ms), so it got its time to settle. Its three false starts (a photo of the last session passed for the picture, 2 a second) are left out. AnyDesk then removed from both devices |
| 2026-12-22, 14:23-14:33, `race.py all`, the rewritten LightSpeed (`dc8a5e9`), as the installed program | App icon to live desktop, every tap counted | **267 ms** median, 252 to 285, 5 of 5 | VNC 905 (876 to 1024). RustDesk 1103 (1046 to 1143), 1 of 5 failed. Moonlight 4314 (4292 to 6340). Chrome Remote Desktop 4899 (4515 to 5445) | 5 rounds; a rival stops after 3 once it has clearly lost. AnyDesk was no longer installed |
| same | Back to the app after 4 s in another | **169 ms** median, 164 to 181 | VNC 246 (240 to 258). RustDesk 247 (241 to 257). Chrome Remote Desktop 332 (299 to 360). Moonlight 1848 (1806 to 1984) | |
| same | Tap to changed picture, 50 taps, rivals 30 | **75.8 ms** median, 56 to 114 | Moonlight 96.2 (78 to 123). Chrome Remote Desktop 137 (99 to 309). VNC 373 (339 to 488). RustDesk not measured, as before | |
| same | Smoothness by Android's own record, counts of 3 s | **59.9** pictures a second, 59.2 to 60.4 | Moonlight 53.4 (53.3 to 56.0). VNC 24.1. Chrome Remote Desktop 21.1. RustDesk 18.7 | Longest freeze: 44 ms, Moonlight 45: equal |
| 2026-12-22, 14:34-14:51, the same race twice more, 7:57 and 8:23 minutes | All four, medians of the two races | icon **282, 268**; back **188, 185**; change **73.8, 73.2**; smooth **59.4, 59.7** | Best rival each time: VNC 874, 872; RustDesk 244, 227; Moonlight 100, 101; Moonlight 52.6, 53.6 | Won all four both times. Two LightSpeed visits of the last race had a freeze of about 0.4 s (one counted 52.6 pictures a second); cause not known |
| 2026-12-22, all three races above | Tap to change, the **first** tap of a visit apart from the other nine | first **98 ms** median (15 visits), others 73 | Moonlight 99 first (9 visits), 100 others. Chrome Remote Desktop 172, 131. VNC 368, 364 | On the first tap LightSpeed and Moonlight are equal. It was so before the rewrite too |
| 2026-12-22, 19:52, `race.py all --only LightSpeed`, the full version (`98c7f1a`), experimental interface on | All four, medians | icon **293 ms** (280 to 306, n = 9); back **179** (165 to 208, n = 9); change **77** (54 to 113, n = 90); smooth **59.7** (54.3 to 60.5, n = 9) | None that evening | About the same as the small version of the afternoon (268, n = 15; 181, n = 15; 74, n = 150; 59.6, n = 15). Longest wait between two pictures: middle 44 ms, once 250 |
| 2026-12-22, 21:01-21:08, `race.py all --only rdp`, 3 rounds of 5 | All four, medians | Not in the same sitting: the row above, on the slower laptop | Windows Remote Desktop: icon **1637 ms** (656 to 2321, n = 14, 1 of 15 failed); back **525** (518 to 552, n = 14); change **108** (68 to 441, n = 140); smooth **31.5** (n = 14) | Windows App 11.0 on the phone, direct touch, its own picture size. **Another PC**: Windows Home can't be controlled this way, so this was the much faster desktop with Windows 11 Pro, 31 to 96% busy with other work. Its best icon time is still over twice our median |
| 2026-12-23, 00:01:41-00:10, `race.py all --against parsec --full`, 10 rounds each in turns. **Raced beside Parsec's leftover**: its program was still packing pictures during most of our visits, see the race of 02:17:09 below | App icon to live desktop, every tap counted | **298 ms** median, 272 to 373, 10 of 10 | Parsec 2372 (2083 to 3357, 10 of 10) | The full version on both sides, experimental interface on, 1440p at 90 a second and 49 Mbps asked for; the laptop shows and sends 1080p60 at most. Parsec 150-97e on the phone, at its defaults: 1080p, H.265 by the graphics chip, fullscreen, OpenGL, VSync on. A tap clicks under the finger, there is no touch mode to choose. No build and nobody at the laptop. The phone taps "Connect" again after half a second; tapping once is no quicker for it (2708 against 2640 ms, n = 5 each) |
| same | Back to the app after 4 s in another | **194 ms** median, 166 to 248, n = 10 | Parsec 774 (573 to 1213, n = 10) | |
| same | Tap to changed picture | **83 ms** median, 55 to 156, n = 100 | Parsec 103 (75 to 145, n = 90); 10 of its 100 taps failed, all in its first visit | Single taps overlap. The first tap of our visits is the slow one, 104 to 156 ms (n = 10) |
| same | Smoothness by Android's own record, counts of 3 s | 56.7 pictures a second, 38.6 to 58.8, n = 10. Longest wait 58 ms (44 to 300) | **Parsec 59.0, 37.7 to 60.7, n = 10: slightly ahead, not a win for us.** Longest wait 51 ms (33 to 114) | Both showed nearly all the laptop's window drew. In 3 of our visits and 2 of Parsec's the laptop was at 57 to 94% for another reason and drew only 41 to 50; without those 57.8 (n = 7) against 59.4 (n = 8). During our visits the laptop was a little busier (about 45% against 37) |
| 2026-12-23, 02:17:09-02:36, the same race again, but every visit, ours and theirs, first waits until nothing uses the video part of the laptop's graphics chip | App icon to live desktop, every tap counted | **294 ms** median, 272 to 545, n = 10 | Parsec 2694 (2355 to 3918, n = 10) | Parsec's program goes on packing pictures for 62 s after its app is closed by force (61.8 to 61.9, n = 3) and 66 s after Home alone (66.0 to 66.3, n = 3), so this is Parsec's doing, not the race's. The race of 00:01:41 carried that in most of our visits. All 20 visits found the chip idle within 64 s. Our app `c702bfc` |
| same | Back to the app after 4 s in another | **194 ms** median, 163 to 242, n = 10 | Parsec 808 (326 to 933, n = 10) | |
| same | Tap to changed picture | **78 ms** median, 54 to 254, n = 100 | Parsec 107 (82 to 161, n = 100) | First taps alone: 119 (93 to 165, n = 10) against 112 (101 to 148, n = 10), no win there |
| same | Smoothness by Android's own record, counts of 3 s | 56.2 pictures a second, 49.0 to 60.6, n = 10. Longest wait 58 ms (33 to 200) | Parsec 57.9, 8.9 to 60.2, n = 10. Longest wait 58 ms (33 to 134) | **A tie.** The laptop was busier than at midnight (middle 66%, highest 100%) and its window drew only 55.7 a second in our visits (46.3 to 59.6, n = 10) and 56.4 in Parsec's (47.3 to 58.7, n = 10); both showed nearly all of it. Visits where it drew 57 or more: 59.8 (n = 5) against 58.3 (n = 5). Parsec stood still for 2.9 s in one visit |
| 2026-12-23, 08:56:53-09:17, `race.py all --against parsec --full`, version 1.0.0 (`ba639fe`) as the installed program, 10 visits each in turns, after the laptop's background load was cut | App icon to live desktop, every tap counted | **280 ms** median, 260 to 359, n = 10 | Parsec 2384 (2103 to 2639, n = 10) | **Won, p < 0.001.** p here and below: rank test between visits, not single taps, corrected (Holm) for the eight things compared |
| same | Back to the app after 4 s in another | **180 ms** median, 170 to 214, n = 10 | Parsec 600 (566 to 915, n = 10) | **Won, p < 0.001** |
| same | Tap to changed picture | **76 ms** median, 55 to 187, n = 100; first taps alone **77**, n = 10 | Parsec 100 (76 to 261, n = 100); first taps alone 96, n = 10 | **Won, p < 0.001; first taps p = 0.004**, a tie before `touch_ready`. The slowest tap of a visit: 87 against 116, not proven (p = 0.20) |
| same | Smoothness by Android's own record, counts of 3 s | 60.2 pictures a second, 59.1 to 60.7, n = 10. Longest wait 44 ms (33 to 66) | Parsec 59.9, 57.9 to 60.3, n = 10. Longest wait 44 ms (33 to 78) | **A tie** at the 60 the laptop's screen makes (p = 0.37) |
| 2026-12-23, 09:21:28-09:32, the same against Steam Link | App icon to live desktop, every tap counted | **276 ms** median, 247 to 303, n = 10 | Steam Link 8726 (8304 to 9560, n = 10) | **Won, p < 0.001.** Direct touch ("Direct Cursor"), its recommended picture settings. About 3.5 s until its "Start Playing" can be tapped, then Steam opens its full-screen program on the PC |
| same | Back to the app after 4 s in another | **184 ms** median, 164 to 208, n = 10 | Steam Link 238 (202 to 361, n = 8, 2 of 10 failed) | **Won, p < 0.001** |
| same | Tap to changed picture | **80 ms** median, 55 to 689, n = 100; first taps alone 79, n = 10 | Steam Link 106 (81 to 129, n = 80); first taps alone 104, n = 8 | **Won, p < 0.001**, also the first tap, and the slowest of a visit (95 against 118, p = 0.013). Our two worst of all, 181 and 689, were in one visit |
| same | Smoothness by Android's own record, counts of 3 s | 57.8 pictures a second, 50.8 to 60.3, n = 10. Longest wait 44 ms (33 to 122) | Steam Link 59.9, 57.8 to 60.2, n = 8. Longest wait 58 ms (33 to 78) | **A tie** (p = 0.16). The laptop's window drew fewer in our visits; each app showed nearly all of them |

### Each rival at its quickest

Up to the morning of 2026-12-23 the rivals ran at their defaults or what their makers recommend. From that evening on each one has the settings that made it
quickest here, tried one by one with `race.py --hands`:

| Rival | Its settings | What that did (all n are single taps or drags of a trial visit) |
|---|---|---|
| Nightjar with Rubylight, a new fork of our own origins and the closest rival | "Lowest delay", "Render through Vulkan" and "Vulkan front buffer" on | Tap 73.5 ms (n = 30) with its front buffer, 88.6 (n = 30) with Vulkan alone. PyroWave, its other format, needs about 400 Mbps and was not tried |
| CrossDesk | Its "Smooth" setting, 120 pictures a second, "Native touch" on, as drags do nothing without it. By home address, not through its makers' server | Tap 90 ms (n = 10) with native touch, 78 (n = 10) without, so its taps could be about 12 ms quicker than in the race, and still behind |
| Steam Link | Video "Fast" instead of "Beautiful", low latency video on, direct touch | Tap 103 ms (n = 10) |
| Parsec | VSync off on the phone, H.265 | Tap 102 ms (n = 10) |
| Moonlight with Sunshine | "Prefer lowest latency", 90 a second | |
| AVNC with TightVNC | The server looks for changes every 30 ms, its quickest | |
| RustDesk | "Optimize reaction time". Its taps never click on this PC, so only its other measures count | |
| AnyDesk | Best performance, direct touch | |
| Remio | "Ultra – 50 Mbps · 90 fps", direct touch, only at home | |

Coming back is timed by each app's icon. Nightjar and Moonlight are opened by their own shortcut, which skips their menus; Nightjar's normal icon takes as long
to come back, 2046 to 2320 ms (n = 5) against 2283 (n = 1). The race comes back after 4 s; longer breaks are the rows about 15 s above. After 170 s
LightSpeed's kept connection ends, and coming back is an opening again.
Not raced: TeamViewer, RealVNC, Splashtop, NoMachine, Jump Desktop, UU Remote, ToDesk, DeskIn and AnyViewer, which need an account or money. Remio's installer
makes Windows trust a private person's certificate, so it was never run: the program was unpacked and cut off from the internet. The race of 2026-12-23, 08:14 is void: two test windows were open.

Two more races of that afternoon (14:00 and 14:07) were stopped after three visits to change the program; LightSpeed's numbers in them were normal. All races used `dc8a5e9`; the version installed since, `228f28c`, has not been raced.

**What the rows about connecting prove, and no more:** reconnecting to a PC that is awake and was used a minute or two before, on home Wi-Fi, by a tap on
the PC in the app's list. In the first two rows LightSpeed was `e96550f` on the PC and `e658d1b` on the phone. In the last one a Chrome Remote Desktop session
may have stayed open in the background during some of the others' turns; LightSpeed and VNC timed the same as without it. Not raced: after hours unused, away from home.
In the first two rows the picture was a still window of a known colour; since then the colour changes before every connection, so an old
picture can't pass. A few connections just before the published race were trial runs of the script, which could not time Moonlight yet; not kept.

**Trust:** A = instrument (light sensor, NVIDIA's LDAT click-to-light meter) or paper, method published. B = app's own timers or
a user's stopwatch, conditions given. C = made by a seller, or conditions missing. D = claim with no visible method.
"Search only" means the page itself could not be opened and the number comes from a search summary: check before quoting.

## What to beat

| Measure | Best credible number | 5% better | Can we compare? |
|---|---|---|---|
| Tap to first live picture | Parsec 1.0-1.4 s, PC to PC (C) [1] | **0.95 s** | Loosely. A competitor made it, start and end undefined. No Android figure exists for any product |
| PC picture to client picture, same network | Moonlight 4K60 about 12-20 ms, stopwatch photos (B) [2] | **11.4 ms** | PC to Mac, one user |
| Same, best claim | Kyber 8 ms, 240 Hz lab (C) [3] | **7.6 ms** | Maker's own lab, method not given |
| Click to light, same network | Moonlight 8-12 ms, Parsec 10-16 ms (C) [4] | **7.6 ms** | Wired laptop at 144 Hz. Looks too good: a bare PC measured 21 ms at 144 Hz [5] |
| Click to light, over the internet | GeForce NOW about 17 ms, range 16-20 (search only) [6]; another tester got 27 ms average (search only) [7] | **16.2 ms** | 360 pictures/s at NVIDIA's own event |
| Click to light, office remote desktop | Citrix 58 ms at 60 pictures/s (A) [8]; Amazon DCV 65-75 ms with 20 ms of network (A) [9] | **55 ms** | Desktop clients, 2020-2023 versions |
| Delay added over sitting at the PC | Parsec 7 ms (C, 2017, one example) [10] | **6.6 ms** | 240 Hz PCs, Parsec's own test |
| Phone: decode one picture, any phone | 0.39 ms AV1, Galaxy S25 Ultra (B) [11] | **0.37 ms** | 1080p60 clip, not a live stream |
| Phone: decode, Google chip | 4.52 ms AV1, Pixel 9a (B) [12] | **4.3 ms** | Two chip generations newer than our Pixel 7. Same clip gave 5.61 a day later |
| Phone: picture received to shown | 17.2 ms at 90 pictures/s on a 120 Hz screen (B) [13] | **16.3 ms** | Snapdragon 8 Gen 2 handheld |
| PC: whole time per picture | 3.21-3.28 ms, RX 7900 XT, AV1, 1968x2184 at 120/s (B) [14] | **3.05 ms** | Ours is 2.7-2.9 ms at 1440p, with 14% fewer pixels: about level |

**The floor for a phone:** a Pixel 7 Pro needs 48.2 ms from touch to light in a plain local app (A) [15]. No remote app can be measured
fairly without subtracting that. **Nobody has published touch-to-light for any remote desktop on Android**, so a careful result of
ours would be the first. The fair goal is "milliseconds added over a local app on the same phone".

`tools/delay.py` (new, uncommitted when this was written) starts at a simulated finger lift and stops at a screen capture. It leaves
out the touch sensor and the panel, so its numbers must not be put next to the click-to-light rows. Use it to compare apps on one phone.

## a) Delay, by product

| Product | Value | Conditions | Date | Trust |
|---|---|---|---|---|
| Bare PC, nothing remote | 20.98 ms at 144 Hz, 24.39 at 120, 52.19 at 60 | LDAT, 5 runs of 100 clicks | Mar 2023 | A [5] |
| Moonlight | 8-12 ms median, 14-22 worst 5% | RTX 3080, wired, 144 Hz laptop, high-speed camera, 500 samples | May 2026 | C: seller of a rival [4] |
| Moonlight | about 12-20 ms, picture to picture | 4K60, RX 6900 XT to Mac | late 2026 | B [2] |
| Parsec | 10-16 ms median, 18-28 worst 5% | as the first Moonlight row | May 2026 | C [4] |
| Parsec | 23 ms against 16 ms at the PC | 240 Hz, 1000 pictures/s camera, wired | about 2017 | C [10] |
| Parsec | 90.6 ms against 39.8 at the PC: 50.8 added | 1080p60, Digital Foundry video quoted in a sponsored article | 2021 | C, second-hand [16] |
| Steam Remote Play | about 20 ms, Moonlight 18-20 | TechSpot, iPad Pro client, method not seen | about 2020 | D (search only) [17] |
| Steam Link | 38-45 ms against Moonlight 14-24 | Compiled from unnamed tests on different hardware | Oct 2026 | D (search only) [18] |
| GeForce NOW | about 17 ms (16-20) | Overwatch 2, 1080p, 360/s, LDAT, NVIDIA event | Aug 2025 | B (search only) [6] |
| GeForce NOW | 27 ms average | Same game, LDAT, 5 ms network | Aug 2025 | B (search only) [7] |
| Microsoft RDP | 52 ms median | Two PCs, 60 Hz, photos of a counter, 5-10 samples | 2020 | C: paid for by AnyDesk [19] |
| AnyDesk | 32 ms median | same | 2020 | C [19] |
| AnyDesk | 9.5 ms average | Another paid test, wired, 59 Hz | Sep 2020 | C [20] |
| TeamViewer | 17 ms median | same as RDP row | 2020 | C [19] |
| RealVNC | 15.5 ms median | same | 2020 | C [19] |
| Splashtop | 100 ms median, at 13 pictures/s | same | 2020 | C [19] |
| Citrix HDX | 106 ms at 30/s, 58 ms at 60/s | LDAT, no graphics card, 144 Hz screen | Apr 2023 | A [8] |
| VMware Blast | 60/s is 53 ms (45%) faster than 30/s | LDAT. Totals only in charts I could not read | Apr 2023 | A [21] |
| Amazon DCV | 65-75 ms at 100-120 Hz, about 90 at 60 Hz | Light sensor, cloud PC, 20 ms network, version 2020.2 | page undated | A [9] |
| Remote browser start-up | 83-109 ms typing, local Chrome 37-42 | Light sensor, 16 ms network, 33-77 samples | Sep 2021 | A [22] |
| Kyber (makers of VLC) | about 8 ms, picture to picture | 240 Hz lab, no other details | 2025 | C [3] |
| CrossDesk (WebRTC type) | 50 ms or more | 4K60, AMD PC to Mac, 3 ms network | late 2026 | B [2] |
| GPU encoders through WebRTC | 5 frames (83 ms) at best; AMD 6-9 frames | 4K60, timecode photos, laptop Radeon 780M | Dec 2025 | A [23] |

The two AnyDesk-funded reports disagree with each other by three times for AnyDesk itself. Photos of a counter on 60 Hz screens
cannot resolve less than about 17 ms (their own remark). Treat every number in them as "roughly one to three frames".

**No credible measurement found:** Chrome Remote Desktop, RDP with AVC444 or RemoteFX, RustDesk, Jump Desktop Fluid, NoMachine,
HP Anyware/PCoIP (HP gives only estimates), Tailscale as a transport, Steam Link on Android. Blogs print figures for some of
these with no method; they contradict each other and are left out.

**What the parts cost:** AMD host stages: capture, hand-in and hand-off about 0.1 ms each, the rest is encoding [14]. The biggest measured part on
a fast phone is waiting for the screen (17 ms), not decoding (about 1-1.5 ms) [13][24]. On our Pixel 7, decoding is 9-13 ms, so both matter.

## b) Tap to first live picture

| Product | Value | Conditions | Trust |
|---|---|---|---|
| Parsec | 1.0-1.4 s | Windows to Windows, 200 Mbps Wi-Fi, 15 km, average of 5, mid-2026 | C [1] |
| AnyViewer | 1.2-1.6 s | same; this is the publisher | C [1] |
| RustDesk | 1.2-1.7 s | same; logos look swapped with RealVNC | C [1] |
| AnyDesk | 1.3-1.7 s | same | C [1] |
| Splashtop | 1.5-2.0 s | same | C [1] |
| RealVNC | 1.8-2.5 s | same | C [1] |
| TeamViewer | 2.5-3.2 s | same | C [1] |

That page also lists file speeds its own network could not carry, so its numbers are doubtful. **No measurement found** for Moonlight,
Steam Link, GeForce NOW, Chrome Remote Desktop, RDP, Jump, NoMachine, HP Anyware, Citrix or DCV, nor for any product on Android.
To claim "fastest", time rivals ourselves on the Pixel with one method.

## c) Android: what sets the floor

**Decode time, middle value, 1080p60 clip, same benchmark app (B)** [11][12]

| Device | Chip | H.264 | HEVC | AV1 |
|---|---|---|---|---|
| Galaxy S25 Ultra | Snapdragon 8 Elite | 0.60 | 0.55 | 0.39 |
| Alldocube iPlay 70 Mini Ultra | Snapdragon 7+ Gen 3 | 1.35 | 1.10 | none |
| Pixel 9a | Tensor G4 | 5.92-8.00 | 6.97-7.73 | 4.52-5.61 |
| Galaxy S24+ (Exynos model) | Exynos 2400 | 12.79 | 12.72 | 10.53 |

- Snapdragon 8 Gen 3: **no measurement found**. Neighbours: 8 Gen 2 HEVC 1.43-1.49 ms live [24], 8 Elite above.
- Tensor G2: **no outside measurement found**. Ours: 9.4-12.8 ms.
- **Snapdragon 7+ Gen 3 has no AV1 decoder listed** in Qualcomm's own sheet (VP9, H.264, H.265 only) [25]. Use HEVC there.
- **Samsung and Google chips slow the decoder down when the load looks light.** Users of an Exynos S24+ saw 12 ms drop to 5 ms just by starting a
  screen recording [26]. One app author reports the clock held at 100-200 MHz, and 17-25 ms falling to 8.45 ms when a small dummy
  encoder keeps it at 845 MHz (C, no test conditions) [27]. A video player got 40 ms down to 18 ms per frame by declaring a higher
  "operating rate" (how fast the app says it will feed the decoder), in work on Pixel AV1 [28].
  Our own data fits: 90 pictures/s decoded in 9.4 ms each, 60 pictures/s in 11.9.

**Screen**

- Received to shown: 17.2 ms at 90/s and 20.0 ms at 60/s on a 120 Hz screen [13]. "Balanced" pacing costs 25 ms against 17 for "lowest latency" [13]. We already default to lowest.
- One refresh is 16.7 ms at 60 Hz, 11.1 at 90 (Pixel 7), 8.3 at 120.
- Front-buffered drawing (writing straight to the picture on show): documented by Google, may tear, **no before/after measurement found**. Nightjar ships it but says it cannot measure when the picture appears [29].

**Touch to light in a local app** (light-sensor-style WALT tool, one reviewer, A/B)

| Device | Total |
|---|---|
| Pixel 7 Pro (10-120 Hz, rate during test not stated) | 48.2 ms, Oct 2022 [15] |
| Xiaomi Pad 6 Pro (rate not stated) | 47.8 ms, Apr 2023 [30] |
| iQOO Pad Ultra | 35.1 ms at 120 Hz, 28.4 at 165 Hz, Oct 2026 [31] |
| REDMAGIC 12 Pro | 33.9 ms at 120 Hz, 24.4 at 185 Hz, Dec 2026 [32] |

Raising the screen rate is worth 7-10 ms. Doubling touch sampling from 120 to 240 Hz can save at most 4.2 ms (arithmetic).

**App opening**

- Android's home screen plays a **500 ms** opening animation; the app's window fades in from 25 to 75 ms (`APP_LAUNCH_DURATION`, `APP_LAUNCH_ALPHA_*` in the current source, A) [33]. The Pixel launcher is closed and could differ.
  A picture ready before 500 ms lands inside the animation, so it looks instant.
- Xiaomi HyperOS and Samsung One UI: **no measured length found**, only opinions.
- Baseline profile (a list of code the phone compiles in advance): Google says about 30% faster code from first launch; a startup profile adds about 15% [34].
  Blogs report 16-37% faster cold starts (847 to 538 ms in one) [35].
- Apps not installed from Google Play may not be compiled until the phone's overnight clean-up [34]. A freshly installed build is therefore slower than the same build next day.
- Google's other advice: load nothing you don't need at start, keep the first screen flat, don't add a splash activity [36].

## d) PC

| What | Value | Conditions | Trust |
|---|---|---|---|
| AMD, whole host time | 3.21-3.28 ms, worst 1% 3.37-3.74 | RX 7900 XT, AV1 HDR, 1968x2184, 120/s, Sep 2026 | B [14] |
| AMD, encode only | 2.28-2.47 ms | AV1 1080p120, 50 Mbps, "speed" was fastest, Jul 2026 | B [14] |
| RX 9070 XT, host time | about 4.2-5 ms | 4K60 on Linux, not our encoder path | B (search only) [37] |
| AMD HEVC against AV1 | within about 0.7 ms either way | RX 7900 XTX, Linux Vulkan: 4K120 AV1 4.81, HEVC 5.52, H.264 5.53 | B (search only) [38] |

- **RX 9070 XT on Windows at 1440p: no outside measurement found.** Our 2.7-2.9 ms is the best data we have.
- **Slice output** (sending the top of a picture while the bottom is still being encoded): AMD's encoder library offers it, off by default; the HEVC guide calls it "tile" output and needs a capability check [39]. No measured saving found. Our code sets slices per picture but not this output mode.
- **Desktop Duplication against Windows Graphics Capture** (two ways to read the screen): evidence conflicts. One developer saw 48-50 ms against about 30 ms, GPU and method not given (C) [40].
  A seller claims 3.2-4.8 ms for Duplication without testing the other (C) [41]. Settle it here with `delay.py`.
- **Waiting for the monitor:** checking the screen on a timer not tied to Windows' own drawing costs about 8.3 ms on average at 60 Hz, by one estimate [2]. Reading a picture before Windows finishes drawing it: no measurement found.

## e) What others do that a Moonlight-type app doesn't

| Idea | Who | Evidence |
|---|---|---|
| Remembered security handshake (0-RTT) | QUIC and TLS 1.3 apps | Handshake computing falls from 8-9 ms to about 2.3-2.6; saves whole network round trips, so 82 ms or more on mobile (search only) [42] |
| One connection for everything | Kyber: video, sound and commands on one QUIC link [3] | Saving not measured |
| Decode before the whole picture arrives | Nightjar, for its own video format only | Up to 2.5 ms on a wired link by its own estimate; not yet measured [43] |
| Same on Android's normal decoders | Nobody found | Android's guide says a partial picture waits for its last piece [44], so expect little |
| Pointer drawn on the phone | RustDesk, Nightjar, patents | Removes the whole trip for pointer movement. No measurement found |
| Send only the changed part | Suggested by [22] | Comparing a 4K screen took under 2 ms on one core |
| Touch prediction | Google's stylus tools | Helps drawing and dragging only. No measurement found |
| Error-correction choices | Moonlight, Nightjar | No latency measurement found. Our first picture leaves the PC in about 0.1 ms, so little to win on home Wi-Fi |

## Ideas for LightSpeed, best first

"Expected" is measured elsewhere unless marked *estimate*. Prove each here before keeping it.

| # | Idea | Expected saving | Why we think so |
|---|---|---|---|
| 1 | **Compile the app ahead of time**: ship baseline and startup profiles, and install them during our own install | 16-37% of the phone's part of a cold start; likely 100 ms or more (*estimate*) | [34][35]. The app ships none today. Measure first: `perf.py open` straight after install, then after `cmd package compile -m speed -f app.lightspeed` |
| 2 | **Keep the connection for a minute after leaving the app**, video paused | Most of the 801-1009 ms return (*estimate*) | Nothing needs setting up again except one full picture. Costs a little battery; needs a clear time limit |
| 3 | **Warm the PC up when its program starts**, not after the first connection | Up to about 200 ms, first connection only | PC log: request to first encoded picture took 323 ms the first time, then 156, 96, 85, 81, 84. One log |
| 4 | **Shorten the 60 ms hold on a first finger** (`HOLD_TOUCH_MS` in `Game.java`) | Up to 60 ms on presses and drags; about nothing on a quick tap, which Windows acts on at lift | Read in the code. Send the pointer position at once and hold only the press, or send the press and cancel it if a second finger lands. Must not click under a pinch. `delay.py` times from the lift, so it can't see this |
| 5 | **Fold the last setup question into the launch request, and start the screen and encoder on launch** | About 40 ms | PC log: 19-34 ms from launch reply to the phone's setup message, then 16-21 ms to answer it (39-49 on the first two connections) |
| 6 | **Stream at the monitor's own size when it is smaller** | 2-3 ms decode, plus PC time | Ours: 1080p 9.5-10.4 ms, 1440p 12.8. The log shows a 1920x1080 monitor being enlarged to 2560x1440 before sending |
| 7 | **Keep the monitor at 120 Hz or more while connected** | About 4 ms less waiting (arithmetic) plus 2.5 ms decode (ours) | Local PCs: 52 ms at 60 Hz, 24 at 120 [5]. Changes the owner's screen, so ask |
| 8 | **Wake the Pixel's video decoder** | 3-6 ms | [26][27][28]. Try in this order: a moderate operating rate (240, not the maximum) for Google's AV1 decoder, which gets none from our code; the two extra Exynos settings Nightjar sends [24]; last, a dummy encoder, which costs heat |
| 9 | **Show pictures one refresh sooner**: front buffer, or hand pictures to the screen with an exact target time | Up to 11 ms at 90 Hz (*estimate*) | Received to shown is about two refreshes elsewhere [13]. Risk: tearing. Hard to measure without a camera |
| 10 | **Remember the secure handshake between launches** | 5-10 ms at home (*estimate*), one or more round trips away from home | [42]. Replayed requests must be harmless |
| 11 | **Try Windows Graphics Capture** in place of Desktop Duplication | Unknown, could be worse | [40] against [41]. One setting and one `delay.py` run |
| 12 | Draw the pointer on the phone in trackpad mode | The whole trip, for pointer movement only | A setting exists, off by default (`checkbox_mouse_local_cursor`) |
| 13 | Slice output from the PC | Under 2 ms (*estimate*) | Encoding is under 3 ms in all, and Android waits for the full picture. Do last |

HEVC against AV1 is not worth more time on the Pixel: ours are within noise.

## Sources

1. https://www.anyviewer.com/best/psc-alternative.html
2. https://github.com/kunkundi/crossdesk/issues/698
3. https://jbkempf.com/ and https://streaminglearningcenter.com/codecs/an-interview-with-jean-baptiste-kempf-of-kyber.html
4. https://tenvoai.com/blog/moonlight-vs-parsec
5. https://www.go-euc.com/measuring-input-latency-in-virtual-desktops-introduction-and-baselines-of-the-nvidia-ldat-research/
6. https://www.pcgamer.com/hardware/i-got-my-hands-on-nvidia-geforce-nows-new-rtx-5080-upgrade-and-i-couldnt-tell-the-games-werent-running-locally-but-4k-with-frame-gen-was-a-little-laggy/ (repeated in https://mygwl.com/cloud-services/is-cloud-gaming-esports-ready-what-modern-input-lag-benchmarks-actually-show/)
7. https://www.techpowerup.com/340223/hands-on-with-the-latest-nvidia-rtx-features-and-technologies-at-gamescom
8. https://www.go-euc.com/measuring-input-latency-in-virtual-desktops-citrix-hdx/
9. https://www.ni-sp.com/knowledge-base/other-topics/click-to-photon/
10. https://parsec.app/blog/testing-game-streaming-input-latency-on-parsec-with-diy-instructions-49ae838f45a7 (undated; 2017 is inferred)
11. https://github.com/RamazanKara/nightjar/blob/main/docs/devices.md
12. https://github.com/RamazanKara/nightjar/issues/26 (Oct 2026)
13. https://github.com/RamazanKara/nightjar/blob/main/docs/measurements.md
14. https://github.com/RamazanKara/Vibepollo/releases
15. https://androplus.jp/en/entry/google-pixel-7-pro-review/
16. https://jonnyelwyn.co.uk/film-and-video-editing/using-parsec-remote-desktop-for-video-editing/ (original video: https://www.youtube.com/watch?v=BKd6vTE3xgk, not watched)
17. https://www.techspot.com/article/2198-steam-remote-play-vs-moonlight/
18. https://unixgaming.org/moonlight-vs-steam-link-2026/
19. https://www.scnsoft.com/files/performance-testing/performance-testing-report-anydesk.pdf
20. https://www.passmark.com/reports/Remote_Desktop_Products_Performance_Benchmark_2020_Ed1.pdf
21. https://www.go-euc.com/measuring-input-latency-in-virtual-desktops-vmware-blast/
22. https://thume.ca/2022/05/15/latency-testing-streaming/
23. https://arxiv.org/abs/2511.18688
24. https://github.com/RamazanKara/nightjar/blob/main/docs/decoder-flags.md
25. https://docs.qualcomm.com/doc/87-73943-1/87-73943-1_REV_B_Snapdragon_7__Gen_3_Mobile_Platform_Product_Brief.pdf
26. https://github.com/moonlight-stream/moonlight-android/issues/1285
27. https://github.com/fumetsunoyami/yami-android
28. https://github.com/AmirulAndalib/plezy/pull/138
29. https://github.com/RamazanKara/nightjar/blob/main/docs/video-and-latency.md
30. https://androplus.jp/en/entry/xiaomi-pad-6-pro-china-review/
31. https://androplus.jp/en/entry/vivo-iqoo-pad-ultra-review/
32. https://androplus.jp/en/entry/redmagic-12-pro-review-185hz-liquid-cooling/
33. https://android.googlesource.com/platform/packages/apps/Launcher3/+/refs/heads/main/quickstep/src/com/android/launcher3/QuickstepTransitionManager.java
34. https://developer.android.com/topic/performance/baselineprofiles/overview
35. https://mvpfactory.io/blog/android-baseline-profiles-and-macrobenchmark-in-2026-measuring-real-startup/ and https://moiks.com/blog/android-baseline-profiles-macrobenchmark-with-kotlin-measure-and-optimize-app-performance/ (search only)
36. https://developer.android.com/topic/performance/vitals/launch-time
37. https://github.com/mdj2812/sunshine-vdisplay/issues/1
38. https://github.com/hgaiser/pixelforge/pull/67
39. https://github.com/GPUOpen-LibrariesAndSDKs/AMF/blob/master/amf/doc/AMF_Video_Encode_HEVC_API.md
40. https://github.com/MateosXhukellari/XRenderer/pull/108
41. https://sudarsan.net.in/blog/directx-dxgi-screen-capture-vs-virtual-display-drivers-benchmarks
42. https://arxiv.org/pdf/1902.02531
43. https://github.com/RamazanKara/nightjar/blob/main/docs/early-decode.md
44. https://developer.android.com/reference/android/media/MediaCodec (search only)

Could not be opened: https://tailremote.com/blog/fastest-remote-desktop-benchmark (nine apps over a 240 ms link; measures smoothness, not delay, and ranks its own product first).

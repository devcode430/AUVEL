package com.music.bitchord.data.auvel

sealed interface DevItem {
    val key: String
    val title: String
    val subtitle: String
}

data class DevToggle(
    override val key: String,
    override val title: String,
    override val subtitle: String,
    val default: Boolean = false,
) : DevItem

data class DevChoice(
    override val key: String,
    override val title: String,
    override val subtitle: String,
    val options: List<String>,
    val default: String = options.first(),
) : DevItem

data class DevSlider(
    override val key: String,
    override val title: String,
    override val subtitle: String,
    val min: Float,
    val max: Float,
    val default: Float,
    val unit: String = "",
) : DevItem

data class DevAction(
    override val key: String,
    override val title: String,
    override val subtitle: String,
    val actionLabel: String = "Open",
) : DevItem

data class DevInfo(
    override val key: String,
    override val title: String,
    override val subtitle: String,
) : DevItem

data class DevGroup(val title: String, val items: List<DevItem>)

enum class DevTab(val title: String, val subtitle: String) {
    PLAYBACK("Playback", "Sound, queue, gestures, earbuds, sleep — our way"),
    CONTENT("Content Preference", "Home, discovery, library, search, Indian music"),
    APPEARANCE("Appearance", "Glass, light and the look — completely ours"),
    PERFORMANCE("Performance", "Modes, battery, heat and speed for your phone"),
    LOCAL("Local Music", "Music on this phone and home network"),
    STORAGE("Storage", "Downloads, offline, data budget, space control"),
    BACKUP("Backup and Restore", "Your whole setup survives anything"),
    MISC("Miscellaneous", "Stats, memories, study, family and extras"),
}

private fun t(key: String, title: String, sub: String, default: Boolean = false) =
    DevToggle(key, title, sub, default)

private fun c(key: String, title: String, sub: String, vararg options: String) =
    DevChoice(key, title, sub, options.toList())

private fun s(
    key: String, title: String, sub: String,
    min: Float, max: Float, default: Float, unit: String = "",
) = DevSlider(key, title, sub, min, max, default, unit)

private fun a(key: String, title: String, sub: String, label: String = "Open") =
    DevAction(key, title, sub, label)

private fun i(key: String, title: String, sub: String) = DevInfo(key, title, sub)

object AuvelCatalog {

    val playback: List<DevGroup> = listOf(
        DevGroup(
            "Sound",
            listOf(
                t("playback.eq_auto_genre", "EQ presets auto-switch per genre", "Bass for hip-hop, clear vocals for Bollywood — never adjust manually"),
                c("playback.eq_genre_profile", "EQ genre profile", "How aggressively the EQ follows genre", "Gentle", "Balanced", "Bold"),
                t("playback.per_song_trim", "Per-song volume trim", "That one quiet/loud song keeps its own remembered volume"),
                t("playback.intro_outro_trim", "Intro/outro trim per song", "Saved start/end points skip long intros, skits and silence"),
                c("playback.crossfade_curve", "Crossfade curve shapes", "How songs blend, not just how long", "Straight", "S-curve", "Equal-power"),
                s("playback.breathing_gap", "Album breathing gap", "Silence between tracks, album style", 0f, 3f, 0f, "s"),
                t("playback.loudness_guard", "Loudness jump guard", "New idea: sudden loud intros are softened for the first seconds", true),
                t("playback.night_dynamics_soft", "Gentle night volume ceiling", "New idea: caps peaks late at night without pumping"),
            ),
        ),
        DevGroup(
            "Gestures and controls",
            listOf(
                t("playback.gestures", "Gesture controls", "Swipe for next, tap-and-hold for options", true),
                t("playback.two_finger_pause", "Two-finger pause", "Tap player with two fingers anywhere to pause/resume", true),
                t("playback.hold_peek_queue", "Hold-to-peek queue", "Hold artwork to preview next five songs"),
                t("playback.seek_haptics", "Seek haptic landmarks", "Tiny tick every 10s while scrubbing, stronger at chorus", true),
                t("playback.damped_edge_volume", "Damped edge volume", "Edge swipe changes volume slowly, huge indicator, tremor-safe"),
                t("playback.double_tap_seek_undo", "Undoable double-tap seek", "Double-tap skip with 5-second Undo", true),
                t("playback.tremor_filter", "Tremor filter", "Ignores tiny accidental drags, snaps seek to whole seconds", true),
                s("playback.tremor_strength", "Tremor filter strength", "How deliberate a scrub must be", 0f, 100f, 50f, "%"),
                t("playback.chorus_chips", "Chorus map chips", "Intro / Verse / Chorus / Bridge buttons above lyrics"),
                t("playback.big_seek_buttons", "Big seek buttons", "New idea: giant -10s/+10s targets in the player"),
            ),
        ),
        DevGroup(
            "Earbuds and outputs",
            listOf(
                t("playback.one_bud_mono", "One-bud mono mode", "One earbud = mono, half the song never missing"),
                t("playback.auto_one_bud", "Auto one-bud profile", "Mono, centred balance, safe volume cap automatically"),
                t("playback.nirvana_card", "Nirvana Space connect card", "Device, battery if shared, shortcut to boAt app", true),
                s("playback.reconnect_rewind", "Reconnect rewind", "Resume earlier when earbuds reconnect", 0f, 15f, 5f, "s"),
                t("playback.per_device_volume", "Per-device volume memory", "Safe remembered volume per output — nothing blasts", true),
                t("playback.last_bud_log", "Last-connected bud log", "When earbuds last connected, your own place label, zero tracking"),
                t("playback.earbud_pairing_test", "Earbud pairing test", "Short test tone + connected device name"),
                t("playback.car_auto_profile", "Car Bluetooth auto-profile", "Family car = passenger mode + respectful volume"),
                s("playback.shared_speaker_cap", "Shared-speaker volume cap", "Respectful cap on family speaker", 10f, 100f, 70f, "%"),
                t("playback.usb_dac_bitperfect", "USB DAC bit-perfect mode", "Untouched audio to a USB DAC (engine already supports it)"),
                t("playback.bluetooth_codec_ceiling", "Bluetooth codec-aware ceiling", "Caps quality to what Nirvana Space AAC can carry — no wasted data", true),
            ),
        ),
        DevGroup(
            "Queue",
            listOf(
                t("playback.queue_duplicate_guard", "Queue duplicate guard", "Already #7 — move it to next? instead of duplicating", true),
                t("playback.play_later_tier", "Play-later tier", "Long-press adds to a later section after the queue"),
                c("playback.energy_arc_sort", "Energy-arc queue sort", "Reorder upcoming queue by energy", "Off", "Calm to hype", "Hype to calm"),
                t("playback.queue_undo_history", "Queue undo history", "Last five queue edits restorable, even across restarts", true),
                t("playback.locked_shuffle_seed", "Locked shuffle seed", "Save this exact shuffle order as my shuffle"),
                t("playback.album_in_order", "Album-in-order mode", "Locks shuffle/skipping for one album session"),
                t("playback.closing_song", "Closing-song ritual", "Chosen wind-down track on end session, then clean stop"),
                t("playback.passenger_mode", "Passenger mode", "Huge Play/Next/Queue only — nobody fiddles in a moving car"),
                t("playback.state_autosave", "Playback state autosave", "Queue, song, position saved; resume banner after any kill", true),
                t("playback.open_to_last_song", "Open-to-last-song", "App opens straight to last song, skipping home"),
                t("playback.queue_smart_shuffle", "Smart shuffle (no same artist twice)", "New idea: shuffle that spaces artists apart", true),
            ),
        ),
        DevGroup(
            "Sleep, study and sessions",
            listOf(
                t("playback.sleep_fade_glow", "Sleep timer fade-to-glow", "Screen glow fades gently as the timer ends"),
                t("playback.step_down_ladder", "Step-down volume ladder", "Sleep playlist drops one notch per track"),
                t("playback.no_autoplay_after_sleep", "No-autoplay after sleep timer", "Queue parks till morning, earbud taps won't restart"),
                t("playback.pomodoro", "Pomodoro playback", "Focus blocks play, breaks pause/quiet, one local timer"),
                s("playback.study_volume_ceiling", "Gentle study volume ceiling", "Max volume while studying", 10f, 100f, 60f, "%"),
                t("playback.pre_game_hype", "Pre-game hype queue", "Valorant queue: hype playlist + loudness + DND reminder"),
                t("playback.post_game_cooldown", "Post-game cooldown playlist", "Calm playlist + volume step-down after ranked"),
                t("playback.one_song_break", "One-song revision break", "Exactly one song, then auto-pause — break can't become an hour"),
                t("playback.replay_last_song", "One-tap replay last song", "Replay the previous song from the player overlay"),
                t("playback.sleep_fade_out", "Sleep fade-out", "Volume fades gently to zero as the sleep timer ends", true),
            ),
        ),
    )

    val content: List<DevGroup> = listOf(
        DevGroup(
            "Home and discovery",
            listOf(
                t("content.hide_home_sections", "Hide home sections", "Home shows only what you care about"),
                t("content.learn_from_skips", "Mixes that learn from skips", "On-phone only, no server"),
                t("content.mood_sections", "Mood sections", "Chill / workout / focus shelves on or off", true),
                t("content.anti_repeat_radio", "Anti-repeat radio", "Avoids artists played heavily in the last day", true),
                t("content.forgotten_favourites", "Forgotten favourites", "Once constant, untouched 90+ days — resurfaced", true),
                s("content.era_dial", "Era dial", "Discovery filtered to a decade", 1960f, 2020f, 2020f, ""),
                t("content.snooze_artist", "Snooze artist", "Not this artist for 30 days, without disliking forever"),
                t("content.bridge_song", "Bridge song finder", "One song connecting two favourite styles"),
                t("content.three_song_starter", "Three-song artist starter", "Most popular, shortest, most different"),
                t("content.taste_seed", "Five-artist taste seed", "Mixes start personal, stored on phone"),
                t("content.fresh_friday_shelf", "New idea: fresh shelf", "New releases from artists you actually play, weekly"),
            ),
        ),
        DevGroup(
            "Library organisation",
            listOf(
                t("content.smart_shelves", "Smart shelves", "Rules like downloaded + loved + not played recently"),
                t("content.version_grouper", "Version grouper", "Original/live/remix/slowed grouped, preferred in shuffle"),
                t("content.playlist_folders", "Playlist folders and tags", "Study, Gym, Night, Friends — not one long list"),
                t("content.source_shelves", "Source shelves", "Downloads, local, Spotify imports, YouTube likes apart"),
                t("content.duration_builder", "Duration-target builder", "45-minute revision break filled within one song"),
                t("content.playlist_merge_diff", "Playlist merge/diff tool", "Compare two playlists, merge without duplicates"),
                t("content.album_completion_ring", "Album completion ring", "Heard 7 of 11 — tap to see the rest"),
                t("content.discography_timeline", "Discography timeline", "Albums by year on a scrubber"),
                t("content.top_tracks_toggle", "His top tracks vs global top", "Your most-played by that artist, one toggle"),
            ),
        ),
        DevGroup(
            "Search",
            listOf(
                t("content.typo_rerank", "Typo-tolerant local re-rank", "History + fuzzy match floats the meant song up", true),
                t("content.library_only_search", "Library-only search toggle", "Downloads/liked/playlists only — instant, zero network"),
                t("content.saved_searches", "Saved searches shelf", "Frequent searches pinned as chips on home"),
                t("content.hinglish_aliases", "Hinglish search aliases", "dil diya gallan, kesariya match official titles", true),
                t("content.search_history_private", "Private search history", "New idea: searches never leave this phone, one-tap clear"),
            ),
        ),
        DevGroup(
            "Indian music and lyrics",
            listOf(
                t("content.bollywood_era_shelves", "Bollywood era shelves", "90s Kumar Sanu/Udit, 2000s Himesh/Atif, 2010s Arijit"),
                t("content.original_vs_recreated", "Original vs recreated tag", "Badge: original, remake, lofi, sped-up"),
                t("content.festival_templates", "Festival and wedding templates", "Diwali, Holi, sangeet, baraat, mehndi shells"),
                t("content.devotional_morning", "Devotional morning mode", "Bhajan/aarti shelf, gentle ceiling, no film autoplay"),
                t("content.parents_shelf", "Parents' shelf", "Big text, their favourites, separate from your stats"),
                t("content.translation_lyrics", "Translation lyrics", "Lyrics in your chosen language", true),
                t("content.credits_liner", "Credits and liner sheet", "Composer, lyricist, label — fetched on open, cached forever"),
            ),
        ),
        DevGroup(
            "Study content",
            listOf(
                t("content.lyrics_light_filter", "Lyrics-light study filter", "Instrumental/lo-fi preferred while studying"),
                t("content.subject_sessions", "Subject session playlists", "Physics, Chemistry, Maths remember where you stopped"),
                t("content.focus_lock", "Focus lock", "Discovery hides — only queue, downloads, study music"),
                t("content.mock_test_day", "Mock-test day mode", "Only pre-approved focus playlists till you turn it off"),
            ),
        ),
    )

    val appearance: List<DevGroup> = listOf(
        DevGroup(
            "Glass — Beast showpiece",
            listOf(
                t("appearance.glow_glass", "Glow glass edges", "Edges glow softly while glass moves — Full Glass/Beast", true),
                s("appearance.glow_strength", "Glow strength", "How bright the glass rim glows", 0f, 100f, 70f, "%"),
                t("appearance.touch_shine", "Touch shine", "Shine spreads under your fingertip — Full Glass/Beast", true),
                t("appearance.adaptive_glow", "Adaptive glass glow", "Glass brightens gently wherever you press/drag", true),
                t("appearance.tap_hold_trail", "Tap-and-hold glow trail", "Finger leaves a fading glowing trail"),
                t("appearance.specular_sweep", "Track-change specular sweep", "One sweep of light across glass on new song", true),
                t("appearance.brightness_frost", "Brightness-aware frost", "Dark art clearer glass, bright art stronger frost", true),
                s("appearance.glass_tint", "Glass tint strength", "How milky the glass surface is", 0f, 100f, 40f, "%"),
                s("appearance.glass_saturation", "Glass colour pop", "Colour richness seen through glass", 0f, 100f, 60f, "%"),
            ),
        ),
        DevGroup(
            "Glow Settings",
            listOf(
                t("appearance.thumb_glow", "Thumb glow", "Soft purple glow under your thumb wherever you touch", true),
                c("appearance.thumb_glow_colour", "Thumb glow colour", "Pick the colour that follows your thumb", "Purple", "Violet", "Blue", "Gold", "White", "Pink", "Green"),
                s("appearance.touch_glow_intensity", "Thumb glow intensity", "How bright the glow under your fingertip is", 0f, 150f, 100f, "%"),
                s("appearance.touch_glow_spread", "Thumb glow spread", "How far the fingertip glow spreads", 40f, 200f, 100f, "%"),
                t("appearance.glass_press_dent", "Glass press dent", "Pressing glass buttons dents them softly, then they spring back", true),
            ),
        ),
        DevGroup(
            "Player looks",
            listOf(
                t("appearance.immersive", "Immersive mode", "Only album art — no buttons, no text, saves battery"),
                t("appearance.zen_player", "Zen player", "Zero-distraction: music and glass only"),
                t("appearance.curtain_player", "Curtain-open player", "Player opens like a curtain, springy physics"),
                t("appearance.gyro_3d_art", "Gyro 3D album art", "Tilt phone, cover tilts like a real card with moving light", true),
                c("appearance.song_transition", "Song-change cover transition", "Next cover dissolves in like a dream, or flips like a page", "Dissolve", "Page flip", "Off"),
                t("appearance.oled_black_player_v2", "OLED black player", "Player background pure black, no cover-colour blur"),
                t("appearance.night_mode", "Night mode", "Deep black automatically at night, back in the morning", true),
                s("appearance.night_start_hour", "Night mode starts at", "Hour when deep black begins (24h)", 20f, 23f, 23f, ":00"),
                t("appearance.poster_mode", "Typographic poster mode", "Minimalist poster player, gesture toggles it"),
                t("appearance.queue_filmstrip", "Queue filmstrip", "Upcoming songs as a fading film strip"),
                t("appearance.end_credits", "End credits roll", "Artist/album/year roll near song end, player only"),
                t("appearance.artwork_frame", "Artwork colour frame", "Thin frame in the song's main colour, static"),
                t("appearance.light_leak", "Static light leak", "Soft colour wash from one corner, drawn once per song"),
                t("appearance.seek_comet", "Seek comet head", "Seekbar dot glows like a tiny comet, no trail"),
                t("appearance.frosted_queue", "Frosted queue sheet", "Queue over a saved snapshot, not live blur", true),
                t("appearance.focus_lyrics", "Focus-line lyrics", "Current line sharp/bright, neighbours dim", true),
                t("appearance.live_lyrics_glow", "Live lyrics glow", "Current lyric line glows softly while it sings", true),
                c("appearance.screensaver_lyric_colour", "Screensaver lyric colour", "Colour each letter turns as it is sung in the Screensaver", "White", "Gold", "Violet", "Pink", "Blue", "Green"),
                t("appearance.mood_colour", "Song mood colour", "Player tint follows the album art's mood colour", true),
                t("appearance.giant_player", "Giant player mode", "Fewer controls, huge targets, bigger titles"),
                t("appearance.grayscale_player", "Grayscale player", "Monochrome for late-night low stimulation"),
                t("appearance.contrast_scrim", "Contrast scrim autopilot", "Text colour/shading auto-picked from artwork brightness", true),
                t("appearance.player_theme_morph", "Player themes animate on track change", "Smooth morph to new colours, then still", true),
                t("appearance.vinyl_spin", "New idea: vinyl spin artwork", "Artwork rotates slowly like a record while playing (Full Glass/Beast)"),
            ),
        ),
        DevGroup(
            "Themes and identity",
            listOf(
                t("appearance.unlockable_themes", "Unlockable themes", "Themes unlock as you listen more"),
                t("appearance.time_of_day", "Time-of-day themes", "Bhopal morning/evening/night tones — can turn off"),
                t("appearance.crimson_preset", "Crimson colour preset", "Crimson, violet, near-black — colours only"),
                c("appearance.bhopal_season", "Bhopal season palettes", "Summer / Monsoon / Winter by date", "Auto", "Summer", "Monsoon", "Winter", "Off"),
                t("appearance.text_only_home", "Text-only minimalist home", "Pure typography, thin lines, no thumbnails"),
                t("appearance.colourblind_palettes", "Colour-blind-safe palettes", "Accent sets friendly to colour-blind vision"),
                s("appearance.text_scale", "Independent text scaling", "In-app text size, separate from system", 80f, 130f, 100f, "%"),
                t("appearance.left_hand_mirror", "Left-hand mirror mode", "Controls and swipes mirror for left hand"),
                c("appearance.logo_design", "In-app logo design", "Switch the logo mark shown in Settings, boot and hidden menu", "AUVÉL wave", "Ringed planet wave", "Crescent moon play", "D waveform", "Vinyl constellation", "Headphone halo", "Folded page note"),
                t("appearance.boot_signature", "AUVÉL startup animation", "Liquid-metal wave, light sweep, name and tagline on open (under 2s, tap skips)", true),
                t("appearance.custom_font_icon", "Custom fonts and icon", "Your font, your icon (rebrand stage)"),
                t("appearance.deep_haptics", "Deep haptics ripple", "Rich vibration ripple, buttons feel physical", true),
                c("appearance.accent_source", "New idea: accent colour source", "Where accent colour comes from", "Artwork", "Crimson", "Season", "Fixed violet"),
            ),
        ),
        DevGroup(
            "Widgets and other screens",
            listOf(
                t("appearance.widgets_style", "Widgets in AUVÉL style", "Glass widgets, update on song change only", true),
                t("appearance.chorus_widget", "Chorus-line widget", "Song + most memorable lyric line, updates per track"),
            ),
        ),
    )

    val performance: List<DevGroup> = listOf(
        DevGroup(
            "Modes and rules",
            listOf(
                t("performance.auto_screen_off", "Automatic screen-off rule", "Screen off = visuals off, 60Hz, best quality not lossless, autoplay on", true),
                t("performance.auto_screen_on_beast", "Automatic screen-on Beast", "Screen on = Beast, drain capped 10–15%/hr"),
                t("performance.smart_guardrails", "Smart auto-switching guardrails", "Manual wins; low battery steps down, heat strips effects", true),
                t("performance.status_quick_switch", "Status-bar quick switch", "Flip Beast/Balanced in one tap from the top"),
                s("performance.low_battery_stepdown", "Low-battery step-down at", "Below this, modes step down automatically", 5f, 50f, 20f, "%"),
                t("performance.never_beast_low", "Never wake in Beast at low battery", "Crash recovery can't resurrect Beast at 15%", true),
                c("performance.refresh_cap", "Refresh-rate cap by mode", "Everlasting/Balanced 60Hz, Full Glass 90Hz, Beast 120Hz", "Auto by mode", "Always 60Hz", "Always max"),
                t("performance.screen_off_saver", "Screen-off saver overlay", "Everything visual sleeps, only music plays", true),
                t("performance.charger_beast", "Charger Beast", "Charging = Beast tier, unplug = back to previous. Manual always wins", true),
            ),
        ),
        DevGroup(
            "Battery and heat",
            listOf(
                i("performance.battery_meter", "Battery session meter", "Real %/hour this session — proof, not guessing"),
                t("performance.thermal_guard", "Thermal guard", "Phone heating = effects step down, music never stops", true),
                t("performance.wakelock_audit", "Wake-lock audit guard", "Stay-awake lock only while music plays, watchdog releases stuck locks", true),
                t("performance.idle_reaper", "Idle subsystem reaper", "5 min paused = heavy parts shut down, memory freed"),
                t("performance.memory_ladder", "Memory shedding ladder", "Shed caches/effects in steps instead of dying"),
                t("performance.gaming_profile", "Gaming session profile", "Pause downloads, silence app notifications, downloaded only"),
                t("performance.flash_cap", "Flash/motion safety cap", "Hard cap on flashing and rapid colour cycling", true),
                t("performance.reduce_motion", "Reduce-motion switch", "Calms all animation, saves battery"),
            ),
        ),
        DevGroup(
            "Speed and data",
            listOf(
                i("performance.right_sized_art", "Right-sized artwork pipeline", "Small thumbs for lists, one big for player, both saved"),
                t("performance.deferred_startup", "Deferred startup modules", "Last song plays before discovery/stats load", true),
                t("performance.metadata_data_saver", "Metadata data-saver", "Mobile data skips canvas/large art/lyric search"),
                t("performance.safe_mode_launch", "Safe-mode launch", "Two crashes = glass/animations off, explained, one tap back", true),
                a("performance.background_checklist", "Background survival checklist", "Battery unrestricted, autostart, notifications — guided", "Check"),
                t("performance.skip_prefetch_governor", "Skip-aware prefetch governor", "Skipping a lot = stop downloading full next songs", true),
                i("performance.lyrics_cache", "Lyrics disk cache", "Including 'no lyrics' — never search 11 sources twice"),
                t("performance.artwork_colour_cache", "Artwork colour persistence", "Album colours saved, repeat plays skip recompute", true),
                i("performance.home_snapshot", "Home snapshot cache", "Instant home, refresh after 6 hours or pull"),
                i("performance.search_debounce", "Search debounce + thumbnail deferral", "No wasted work while typing/fast scrolling"),
                s("performance.glass_budget", "Glass surface budget", "Max simultaneous glass surfaces before frost fallback", 1f, 8f, 4f, ""),
                t("performance.single_download_thermal", "Single download + thermal pause", "One at a time, pauses hot/slow-charging", true),
                t("performance.network_coalescing", "Network coalescing window", "Small requests batch into one wakeup per song", true),
                i("performance.metadata_cache_timeout", "Metadata cache + call timeout", "Cached, and no call hangs forever"),
                t("performance.notification_throttle", "Notification/widget update throttle", "Update on change only, widgets freeze screen-off", true),
                t("performance.settings_write_batching", "Settings write batching", "Small saves batched, not constant storage writes", true),
                t("performance.cache_first_radio", "Cache-first radio in Everlasting", "Autoplay prefers on-phone songs first", true),
                i("performance.arm64_only", "Faster, smaller build", "Only this phone's chip, heavy unused parts stripped"),
                i("performance.turbo_scroll", "New idea: Turbo scroll", "List rendering tuned for smooth high-refresh scrolling"),
            ),
        ),
    )

    val local: List<DevGroup> = listOf(
        DevGroup(
            "Local and network music",
            listOf(
                t("local.network_library", "Network library", "PC/home-network music inside the app"),
                t("local.folder_watch", "New idea: folder watch", "New files in chosen folders appear automatically"),
                t("local.local_lyrics_files", "New idea: local .lrc lyrics", "Sidecar lyric files next to local songs are used"),
                t("local.local_artwork_fix", "New idea: local artwork repair", "Missing covers fetched once, then cached"),
                t("local.usb_otg_library", "New idea: USB-OTG library", "Songs from a pen drive, no copy needed"),
                c("local.local_sort", "Local sort order", "How local songs are listed", "Title", "Artist", "Recently added", "Folder"),
            ),
        ),
    )

    val storage: List<DevGroup> = listOf(
        DevGroup(
            "Downloads and offline",
            listOf(
                t("storage.one_tap_offline", "One-tap offline download", "Song/playlist offline at your chosen quality", true),
                t("storage.auto_mixtape_wifi", "Auto-download mixtapes on Wi-Fi", "Only Wi-Fi + charging, never data/battery"),
                t("storage.archive_rarely_played", "Archive rarely played", "Not played in 6 months — giant Archive/Keep review"),
                s("storage.download_budget_gb", "Download budget manager", "Storage ceiling; you review oldest unplayed first", 1f, 64f, 16f, "GB"),
                t("storage.trip_pack", "Trip pack builder", "Six hours offline, built from favourites, size shown first"),
                t("storage.download_repair", "Download repair check", "Wi-Fi + charging verifies files, offers repair"),
                t("storage.true_offline", "True offline mode", "Streaming hidden, network fetching stopped — downloads/local only"),
                s("storage.mini_library_mb", "Most-heard mini library cap", "Instant-resume library, never more than this", 50f, 1000f, 400f, "MB"),
                t("storage.corrupt_quarantine", "Corrupt-track quarantine", "Failed download skipped, marked, listed for re-download", true),
                a("storage.folder_setup", "Storage and download folder setup", "Where downloads live, free space on 128GB shown", "Setup"),
            ),
        ),
        DevGroup(
            "Data budget",
            listOf(
                s("storage.recharge_pack_gb", "Recharge pack size", "Your data pack, for cycle budgeting", 0.5f, 10f, 1.5f, "GB/day"),
                s("storage.recharge_day", "Recharge renews on day", "Day of month your pack renews", 1f, 28f, 5f, ""),
                t("storage.budget_warn_80", "Warn at 80% of cycle budget", "Based on real in-app usage", true),
                t("storage.night_window", "Night-data download window", "Queued downloads run only inside night-pack hours"),
                s("storage.night_start", "Night window starts", "Hour downloads may start", 0f, 23f, 0f, ":00"),
                s("storage.night_end", "Night window ends", "Hour downloads must stop", 0f, 23f, 6f, ":00"),
                t("storage.per_song_estimate", "Per-song data estimate", "Rough MB before streaming/downloading on mobile data", true),
                i("storage.data_meter", "In-app data usage meter", "Mobile data this app itself used — real numbers"),
                i("storage.free_space", "Free space on this phone", "Live storage readout"),
            ),
        ),
    )

    val backup: List<DevGroup> = listOf(
        DevGroup(
            "One-file backup",
            listOf(
                a("backup.export_one_file", "One-file full backup", "Settings, playlists, stats, trims, EQ, themes, journal — one file", "Export"),
                a("backup.restore_preview", "Restore with preview diff", "See exactly what changes, checkboxes per section", "Restore"),
                t("backup.scheduled_wifi_charging", "Scheduled backup on Wi-Fi + charging", "Weekly automatic backup to a local folder"),
                t("backup.freshness_nudge", "Backup freshness nudge", "Over 30 days old = one dismissible card, no background checks", true),
                i("backup.last_backup", "Last backup", "When the one-file backup was last exported"),
                a("backup.export_theme", "Export look as theme file", "Colours, font, glass settings — one file", "Export"),
                a("backup.export_playlists", "Playlist export (M3U/CSV/JSON)", "Portable playlists for backup/sharing/import", "Export"),
                t("backup.pre_update_snapshot", "Pre-update snapshot prompt", "Before a new build, export backup first — one tap", true),
                t("backup.auto_backup_before_restore", "New idea: safety snapshot before restore", "Current setup auto-saved before any restore overwrites", true),
            ),
        ),
    )

    val misc: List<DevGroup> = listOf(
        DevGroup(
            "Connected",
            listOf(
                i("connected.identity", "AUVÉL — Connected", "AUVÉL — Beyond the Sound. Signature, version and live config live here"),
                i("connected.app_version", "App version", "This build, to match config files against"),
                a("connected.export_config", "Export config", "Themes, names, small texts and our settings as one JSON file", "Export"),
                a("connected.import_config", "Import config / fix file", "Apply a config or fix file from a file — validated, snapshot taken first, no rebuild needed", "Import"),
                i("connected.last_import", "Last config import", "When a config was last applied"),
                a("connected.daily_report", "Daily report card", "Today's delays, counts and a suggested tweak", "View"),
                a("connected.export_today_log", "Export today's log", "Full measured report for today — share or save", "Export"),
                a("connected.export_week_log", "Export 7-day logs", "Rolling 7 days, sorted by date — share or save", "Export"),
                i("connected.log_days", "Log days stored", "Daily logs kept for 7 days, oldest auto-deletes"),
            ),
        ),
        DevGroup(
            "Hidden menu",
            listOf(
                t("misc.hidden_menu", "Hidden menu", "Flip left-right twice, or triple-tap the Beyond the Sound line — triple-tap also works", true),
                t("misc.feature_flags", "Feature-flag isolation", "Each custom feature behind its own switch", true),
                a("misc.customization_manifest", "Customization manifest", "Everything custom in AUVÉL, maintained in-app", "View"),
                a("misc.upstream_changelog", "Manual upstream changelog viewer", "What changed upstream, fetched only on tap", "Fetch"),
                a("misc.crash_report_export", "One-tap crash report export", "Crash log + version + phone model in one file for Muse", "Export"),
            ),
        ),
        DevGroup(
            "Stats and memories",
            listOf(
                t("misc.prettier_stats", "Prettier stats view", "Codec/bitrate/sample rate, beautifully presented", true),
                t("misc.on_this_day", "On this day", "What you played on this date in past months/years"),
                t("misc.artist_journey", "Artist journey", "First play, favourite, 50th/100th play, biggest month"),
                t("misc.rest_streaks", "Rest-friendly streaks", "Consistency celebrated, rest/exam days never punished"),
                t("misc.milestone_cards", "Milestone cards", "50/100/250 plays — one-time exportable card"),
                t("misc.session_mood_tag", "Session mood tag", "Focused/Calm/Energetic/Low — phone only"),
                t("misc.taste_fingerprint", "Taste fingerprint", "Monthly genre/era/tempo/language/repeats chart"),
                t("misc.year_review", "Year-in-review card", "Top artist, minutes, top song — one image"),
                t("misc.first_song_card", "First-song-of-the-day card", "Resume yesterday or chosen morning opener"),
                t("misc.one_song_journal", "One-song journal", "One-line note on a song — heard this after mock test"),
                t("misc.sleep_log", "Sleep listening log", "You fell asleep during this song; three tracks played after"),
                t("misc.gentle_budget", "Gentle listening budget", "Optional daily minutes, one soft nudge, no guilt"),
                s("misc.daily_budget_min", "Daily listening budget", "Soft target, never a lock", 15f, 600f, 180f, "min"),
            ),
        ),
        DevGroup(
            "Lyrics and sharing",
            listOf(
                t("misc.fill_blank_singalong", "Fill-the-blank singalong", "Hidden lyric words, tap to reveal — memory game"),
                a("misc.lyric_poster", "Lyric poster export", "Favourite line as minimalist poster in song colours", "Create"),
                t("misc.playlist_health", "Playlist health check", "Duplicates, unavailable, missing downloads reported quietly"),
                a("misc.song_qr", "Song/playlist QR code", "Generated on phone, works offline to display", "Show"),
                a("misc.whatsapp_queue", "WhatsApp text queue", "Queue as clean numbered text for family/friend chats", "Copy"),
                t("misc.friend_capsule", "Five-song friend capsule", "Five songs + note as file/QR a friend imports"),
                t("misc.taste_overlap", "Taste overlap checker", "Friend's exported top songs vs yours, on-phone"),
                a("misc.dedication_card", "Song dedication card", "Minimalist image: song, name, date, your message", "Create"),
                t("misc.small_circle_chart", "Small-circle monthly chart", "Close friends' stats, private group top-ten"),
                t("misc.backseat_requests", "Back-seat queue request list", "Family requests typed in, you approve into queue"),
                t("misc.universal_undo", "Universal undo", "5-second Undo for queue/playlist/archive/seek accidents", true),
            ),
        ),
        DevGroup(
            "Study",
            listOf(
                i("misc.jee_countdown", "JEE countdown card", "Days to JEE Main 2027 + study playlist shortcut"),
                a("misc.share_to_assistant", "Share now-playing", "Song, artist, your question — one tap", "Share"),
                a("misc.weekly_digest", "Weekly taste digest for Muse", "Top songs, new artists, skips, forgotten favourites — manual", "Share"),
                a("misc.assistant_playlist_import", "Playlist import", "Paste a playlist, app matches real songs", "Import"),
                a("misc.ask_assistant_song", "Ask about this song", "Song details + your question, never full lyrics", "Ask"),
                a("misc.study_dj_card", "Study DJ request card", "Duration/subject/energy/language for Muse to build from", "Create"),
                t("misc.chapter_session_log", "Chapter-linked session log", "Physics, Rotational — stats show chapters focused"),
                t("misc.results_day_calm", "Results-day calm mode", "Stats/streaks/countdowns hide, calm playlist surfaces"),
                t("misc.family_profiles", "Family profile switcher", "Me/Mom/Dad likes+history apart, downloads shared"),
                c("misc.active_profile", "Active profile", "Whose likes and history are in force", "Me", "Mom", "Dad"),
            ),
        ),
    )

    fun groups(tab: DevTab): List<DevGroup> = when (tab) {
        DevTab.PLAYBACK -> playback
        DevTab.CONTENT -> content
        DevTab.APPEARANCE -> appearance
        DevTab.PERFORMANCE -> performance
        DevTab.LOCAL -> local
        DevTab.STORAGE -> storage
        DevTab.BACKUP -> backup
        DevTab.MISC -> misc
    }

    val allItems: List<DevItem> get() = DevTab.entries.flatMap { groups(it) }.flatMap { it.items }
}

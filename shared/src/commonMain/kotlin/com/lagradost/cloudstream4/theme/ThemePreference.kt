package com.lagradost.cloudstream4.theme

/** Maps persisted theme preference names to [CloudStreamThemeMode]. Shared by all platforms. */
fun perfToMode(perf: String?): CloudStreamThemeMode = when (perf) {
    "System" -> CloudStreamThemeMode.FollowSystem
    "Black" -> CloudStreamThemeMode.Dark
    "Light" -> CloudStreamThemeMode.Light
    "Amoled" -> CloudStreamThemeMode.Amoled
    "AmoledLight" -> CloudStreamThemeMode.AmoledLight
    "Dracula" -> CloudStreamThemeMode.Dracula
    "Lavender" -> CloudStreamThemeMode.Lavender
    "SilentBlue" -> CloudStreamThemeMode.SilentBlue
    "Monet" -> CloudStreamThemeMode.Dynamic
    else -> CloudStreamThemeMode.Dark
}

/** Maps persisted primary color preference names to [CloudStreamPrimaryColor]. Shared by all platforms. */
fun perfToColor(perf: String?): CloudStreamPrimaryColor = when (perf) {
    "Normal" -> CloudStreamPrimaryColor.NORMAL
    "Blue" -> CloudStreamPrimaryColor.BLUE
    "Purple" -> CloudStreamPrimaryColor.PURPLE
    "Green" -> CloudStreamPrimaryColor.GREEN
    "GreenApple" -> CloudStreamPrimaryColor.GREEN_APPLE
    "Red" -> CloudStreamPrimaryColor.RED
    "Banana" -> CloudStreamPrimaryColor.BANANA
    "Party" -> CloudStreamPrimaryColor.PARTY
    "Pink" -> CloudStreamPrimaryColor.PINK
    "CarnationPink" -> CloudStreamPrimaryColor.CARNATION_PINK
    "Maroon" -> CloudStreamPrimaryColor.MAROON
    "DarkGreen" -> CloudStreamPrimaryColor.DARK_GREEN
    "NavyBlue" -> CloudStreamPrimaryColor.NAVY_BLUE
    "Grey" -> CloudStreamPrimaryColor.GREY
    "White" -> CloudStreamPrimaryColor.WHITE
    "Brown" -> CloudStreamPrimaryColor.BROWN
    "Orange" -> CloudStreamPrimaryColor.ORANGE
    "DandelionYellow" -> CloudStreamPrimaryColor.DANDELION_YELLOW
    "CoolBlue" -> CloudStreamPrimaryColor.COOL_BLUE
    "Lavender" -> CloudStreamPrimaryColor.LAVENDER
    "Monet" -> CloudStreamPrimaryColor.DYNAMIC
    "Monet2" -> CloudStreamPrimaryColor.DYNAMIC_TWO
    else -> CloudStreamPrimaryColor.NORMAL
}

/** Preference values shown in the theme picker, in display order. */
val themePreferenceEntries: Map<String, String> = linkedMapOf(
    "AmoledLight" to "Amoled Light",
    "Amoled" to "Amoled",
    "Black" to "Dark",
    "Light" to "Light",
    "Dracula" to "Dracula",
    "Lavender" to "Lavender",
    "SilentBlue" to "Silent Blue",
    "System" to "Follow system",
)

/** Preference values shown in the primary color picker, in display order. */
val primaryColorPreferenceEntries: Map<String, String> = linkedMapOf(
    "Normal" to "Normal",
    "Blue" to "Blue",
    "Purple" to "Purple",
    "Green" to "Green",
    "GreenApple" to "Green Apple",
    "Red" to "Red",
    "Banana" to "Banana",
    "Party" to "Party",
    "Pink" to "Pink",
    "CarnationPink" to "Carnation Pink",
    "Maroon" to "Maroon",
    "DarkGreen" to "Dark Green",
    "NavyBlue" to "Navy Blue",
    "Grey" to "Grey",
    "White" to "White",
    "Brown" to "Brown",
    "Orange" to "Orange",
    "DandelionYellow" to "Dandelion Yellow",
    "CoolBlue" to "Cool Blue",
    "Lavender" to "Lavender",
)

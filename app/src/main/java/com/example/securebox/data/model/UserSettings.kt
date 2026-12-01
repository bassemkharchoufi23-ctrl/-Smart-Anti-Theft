package tn.securebox.data.model

data class UserSettings(
    val emails: List<String> = emptyList(),
    val locEnabled: Boolean = true,
    val videoEnabled: Boolean = true,
    val lockType: String = "pin"
)
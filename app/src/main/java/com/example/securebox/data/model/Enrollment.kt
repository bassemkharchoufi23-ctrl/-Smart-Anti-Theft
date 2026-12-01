package tn.securebox.data.model

data class Enrollment(
    val method: String = "PIN",
    val salt: String = "",
    val wrappedDataKey: String = "",
    val pinHash: String = ""
)
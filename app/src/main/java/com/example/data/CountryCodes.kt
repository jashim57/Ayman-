package com.example.data

data class CountryCodeOption(
    val iso: String,
    val name: String,
    val dialCode: String,
    val flag: String
)

val InternationalCountryCodes = listOf(
    CountryCodeOption("BD", "Bangladesh", "+880", "🇧🇩"),
    CountryCodeOption("IN", "India", "+91", "🇮🇳"),
    CountryCodeOption("US", "United States", "+1", "🇺🇸"),
    CountryCodeOption("GB", "United Kingdom", "+44", "🇬🇧"),
    CountryCodeOption("AE", "UAE", "+971", "🇦🇪"),
    CountryCodeOption("SA", "Saudi Arabia", "+966", "🇸🇦"),
    CountryCodeOption("MY", "Malaysia", "+60", "🇲🇾"),
    CountryCodeOption("SG", "Singapore", "+65", "🇸🇬"),
    CountryCodeOption("QA", "Qatar", "+974", "🇶🇦"),
    CountryCodeOption("KW", "Kuwait", "+965", "🇰🇼"),
    CountryCodeOption("OM", "Oman", "+968", "🇴🇲"),
    CountryCodeOption("DE", "Germany", "+49", "🇩🇪"),
    CountryCodeOption("FR", "France", "+33", "🇫🇷"),
    CountryCodeOption("AU", "Australia", "+61", "🇦🇺"),
    CountryCodeOption("CA", "Canada", "+1", "🇨🇦"),
    CountryCodeOption("PK", "Pakistan", "+92", "🇵🇰")
)

package com.example.utils

import android.content.Context
import android.provider.ContactsContract
import java.security.MessageDigest

data class ShamCountryCode(
    val code: String,
    val labelAr: String
)

data class DevicePhoneContact(
    val id: String,
    val displayName: String,
    val rawPhone: String,
    val normalizedPhone: String,
    val phoneHash: String
)

object DeviceContactsHelper {
    val COUNTRY_CODES = listOf(
        ShamCountryCode("+963", "سوريا (+963)"),
        ShamCountryCode("+966", "السعودية (+966)"),
        ShamCountryCode("+971", "الإمارات (+971)"),
        ShamCountryCode("+20", "مصر (+20)"),
        ShamCountryCode("+962", "الأردن (+962)"),
        ShamCountryCode("+961", "لبنان (+961)"),
        ShamCountryCode("+964", "العراق (+964)"),
        ShamCountryCode("+90", "تركيا (+90)"),
        ShamCountryCode("+974", "قطر (+974)"),
        ShamCountryCode("+965", "الكويت (+965)"),
        ShamCountryCode("+973", "البحرين (+973)"),
        ShamCountryCode("+968", "عُمان (+968)"),
        ShamCountryCode("+212", "المغرب (+212)"),
        ShamCountryCode("+213", "الجزائر (+213)"),
        ShamCountryCode("+216", "تونس (+216)"),
        ShamCountryCode("+1", "أمريكا/كندا (+1)"),
        ShamCountryCode("+44", "بريطانيا (+44)"),
        ShamCountryCode("+49", "ألمانيا (+49)")
    )

    private val ARABIC_DIACRITICS_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED]")

    fun normalizeArabicSearchText(input: String): String {
        val noDiacritics = input.replace(ARABIC_DIACRITICS_REGEX, "")
            .replace("أ", "ا")
            .replace("إ", "ا")
            .replace("آ", "ا")
            .replace("ى", "ي")
            .replace("ة", "ه")
            .replace("ؤ", "و")
            .replace("ئ", "ي")
        return noDiacritics.trim().lowercase().replace(Regex("\\s+"), " ")
    }

    fun buildNameSearchTokens(displayName: String): List<String> {
        val normalized = normalizeArabicSearchText(displayName)
        if (normalized.isBlank()) return emptyList()
        val tokens = linkedSetOf<String>()
        val words = normalized.split(" ").filter { it.isNotBlank() }
        for (word in words) {
            if (word.length >= 2) {
                tokens.add(word)
            }
            val maxPrefix = word.length.coerceAtMost(8)
            for (len in 2..maxPrefix) {
                tokens.add(word.substring(0, len))
                if (tokens.size >= 20) return tokens.toList()
            }
        }
        if (normalized.length >= 2 && tokens.size < 20) {
            tokens.add(normalized.take(40))
        }
        return tokens.take(20)
    }

    fun convertArabicDigitsToLatin(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun normalizePhoneNumber(rawPhone: String, defaultCountryCode: String = "+963"): String? {
        val latin = convertArabicDigitsToLatin(rawPhone).trim()
        if (latin.isBlank()) return null

        val cleanCountry = "+${convertArabicDigitsToLatin(defaultCountryCode).filter { it.isDigit() }}"
        if (cleanCountry.length < 2) return null

        val stripped = latin.filter { it.isDigit() || it == '+' }
        val e164Digits: String = when {
            stripped.startsWith("+") -> stripped.drop(1).filter { it.isDigit() }
            stripped.startsWith("00") -> stripped.drop(2).filter { it.isDigit() }
            else -> {
                val digitsOnly = stripped.filter { it.isDigit() }
                if (digitsOnly.isBlank()) return null
                val ccDigits = cleanCountry.drop(1)
                if (digitsOnly.startsWith(ccDigits) && digitsOnly.length >= ccDigits.length + 7) {
                    digitsOnly
                } else {
                    val localWithoutLeadingZero = digitsOnly.trimStart('0')
                    if (localWithoutLeadingZero.isBlank()) return null
                    ccDigits + localWithoutLeadingZero
                }
            }
        }

        if (e164Digits.length !in 8..15) return null
        return "+$e164Digits"
    }

    fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.trim().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(64)
    }

    fun readDeviceContacts(context: Context, defaultCountryCode: String = "+963"): List<DevicePhoneContact> {
        val result = linkedMapOf<String, DevicePhoneContact>()
        try {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val rawNumber = cursor.getString(numIdx).orEmpty()
                    val normalized = normalizePhoneNumber(rawNumber, defaultCountryCode) ?: continue
                    val hash = sha256Hex(normalized)
                    if (!result.containsKey(hash)) {
                        val contactId = cursor.getString(idIdx).orEmpty().ifBlank { hash.take(12) }
                        val name = cursor.getString(nameIdx)?.trim()?.take(80)?.ifBlank { normalized } ?: normalized
                        result[hash] = DevicePhoneContact(
                            id = "${contactId}_${hash.take(10)}",
                            displayName = name,
                            rawPhone = rawNumber.trim().take(40),
                            normalizedPhone = normalized,
                            phoneHash = hash
                        )
                    }
                    if (result.size >= 400) break
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: Exception) {
            return emptyList()
        }
        return result.values.toList()
    }
}

class SearchRateLimiter(
    private val maxCalls: Int = 15,
    private val windowMillis: Long = 30_000L,
    private val timeProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val timestamps = ArrayDeque<Long>()

    @Synchronized
    fun tryAcquire(): Boolean {
        val now = timeProvider()
        while (timestamps.isNotEmpty() && now - timestamps.first() > windowMillis) {
            timestamps.removeFirst()
        }
        if (timestamps.size >= maxCalls) {
            return false
        }
        timestamps.addLast(now)
        return true
    }

    @Synchronized
    fun remainingWaitSeconds(): Int {
        val now = timeProvider()
        val oldest = timestamps.firstOrNull() ?: return 0
        val remMs = (windowMillis - (now - oldest)).coerceAtLeast(1000L)
        return ((remMs + 999L) / 1000L).toInt()
    }
}

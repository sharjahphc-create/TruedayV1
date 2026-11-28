package com.elisha.trueday.app

import android.speech.SpeechRecognizer
import com.elisha.trueday.app.data.local.TrueDayDatabase
import com.elisha.trueday.app.data.speech.VoiceDictationController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Phase 4 tests verifying:
 * - On-device-only voice dictation error messaging and zero online/Intent fallback
 * - Minimal AndroidManifest permissions (no INTERNET, optional microphone feature)
 * - Explicit Auto Backup & Data Extraction allowlist rules + TRUNCATE Room journal mode
 * - Honest Privacy Policy file matching actual app behavior
 */
class TrueDayPrivacyAndPermissionsTest {

    private fun resolveProjectFile(vararg candidates: String): File {
        val found = candidates.map(::File).firstOrNull { it.exists() }
        assertNotNull("Expected file to exist at one of: ${candidates.joinToString()}", found)
        return found!!
    }

    @Test
    fun `voice dictation error messages handle language packs and never fall back online`() {
        val langNotSupported = VoiceDictationController.errorMessageForCode(
            VoiceDictationController.ERROR_CODE_LANGUAGE_NOT_SUPPORTED
        )
        assertTrue(langNotSupported.contains("language pack", ignoreCase = true))

        val langUnavailable = VoiceDictationController.errorMessageForCode(
            VoiceDictationController.ERROR_CODE_LANGUAGE_UNAVAILABLE
        )
        assertTrue(langUnavailable.contains("language pack", ignoreCase = true))

        val permMsg = VoiceDictationController.errorMessageForCode(
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
        )
        assertTrue(permMsg.contains("Microphone permission", ignoreCase = true))

        val noMatchMsg = VoiceDictationController.errorMessageForCode(
            SpeechRecognizer.ERROR_NO_MATCH
        )
        assertTrue(noMatchMsg.contains("try again", ignoreCase = true))

        // Verify source files enforce strictly on-device recognition with zero online/activity fallback
        val controllerSrc = resolveProjectFile(
            "src/main/java/com/elisha/trueday/app/data/speech/VoiceDictationController.kt",
            "app/src/main/java/com/elisha/trueday/app/data/speech/VoiceDictationController.kt"
        ).readText()
        val controllerCodeOnly = controllerSrc
            .replace(Regex("""/\*.*?\*/""", setOf(RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""//.*"""), "")
        assertTrue(controllerCodeOnly.contains("SpeechRecognizer.createOnDeviceSpeechRecognizer"))
        assertTrue(controllerCodeOnly.contains("SpeechRecognizer.isOnDeviceRecognitionAvailable"))
        assertFalse(
            "VoiceDictationController must not fall back to SpeechRecognizer.createSpeechRecognizer",
            controllerCodeOnly.contains("SpeechRecognizer.createSpeechRecognizer(")
        )
        assertFalse(
            "VoiceDictationController must not call SpeechRecognizer.isRecognitionAvailable",
            controllerCodeOnly.contains("SpeechRecognizer.isRecognitionAvailable(")
        )

        val buttonSrc = resolveProjectFile(
            "src/main/java/com/elisha/trueday/app/ui/components/VoiceDictationButton.kt",
            "app/src/main/java/com/elisha/trueday/app/ui/components/VoiceDictationButton.kt"
        ).readText()
        assertTrue(buttonSrc.contains("if (!onDeviceAvailable) return"))
        assertFalse(
            "VoiceDictationButton must not launch an external RecognizerIntent fallback Activity",
            buttonSrc.contains("StartActivityForResult")
        )
    }

    @Test
    fun `manifest declares only minimal permissions with no internet no exact alarms and optional microphone feature`() {
        val manifestText = resolveProjectFile(
            "src/main/AndroidManifest.xml",
            "app/src/main/AndroidManifest.xml"
        ).readText()

        val declaredPermissions = Regex("""<uses-permission\s+android:name="([^"]+)"""")
            .findAll(manifestText)
            .map { it.groupValues[1] }
            .toSet()

        assertEquals(
            setOf(
                "android.permission.POST_NOTIFICATIONS",
                "android.permission.USE_BIOMETRIC",
                "android.permission.RECORD_AUDIO",
                "android.permission.RECEIVE_BOOT_COMPLETED"
            ),
            declaredPermissions
        )
        assertFalse(manifestText.contains("android.permission.INTERNET"))
        assertFalse(manifestText.contains("android.permission.USE_EXACT_ALARM"))
        assertFalse(manifestText.contains("android.permission.SCHEDULE_EXACT_ALARM"))
        assertFalse(manifestText.contains("android.speech.action.RECOGNIZE_SPEECH"))
        assertTrue(manifestText.contains("""android:name="android.hardware.microphone""""))
        assertTrue(manifestText.contains("""android:required="false""""))
        assertTrue(manifestText.contains("""android:allowBackup="true""""))
        assertTrue(manifestText.contains("""android:dataExtractionRules="@xml/data_extraction_rules""""))
        assertTrue(manifestText.contains("""android:fullBackupContent="@xml/backup_rules""""))
        assertTrue(manifestText.contains(".data.reminder.ReminderRescheduleReceiver"))
        assertTrue(manifestText.contains("android.intent.action.BOOT_COMPLETED"))
        assertTrue(manifestText.contains("android.intent.action.MY_PACKAGE_REPLACED"))
        assertTrue(manifestText.contains("android.intent.action.TIME_SET"))
        assertTrue(manifestText.contains("android.intent.action.TIMEZONE_CHANGED"))
    }

    @Test
    fun `auto backup and data extraction rules allowlist only database and settings with TRUNCATE mode`() {
        val backupRules = resolveProjectFile(
            "src/main/res/xml/backup_rules.xml",
            "app/src/main/res/xml/backup_rules.xml"
        ).readText()
        val dataExtractionRules = resolveProjectFile(
            "src/main/res/xml/data_extraction_rules.xml",
            "app/src/main/res/xml/data_extraction_rules.xml"
        ).readText()

        val expectedDbInclude = """<include domain="database" path="${TrueDayDatabase.DATABASE_NAME}" />"""
        val expectedPrefsInclude = """<include domain="file" path="datastore/trueday_settings.preferences_pb" />"""

        listOf("backup_rules.xml" to backupRules, "data_extraction_rules.xml" to dataExtractionRules).forEach { (name, xml) ->
            assertTrue("$name must include ${TrueDayDatabase.DATABASE_NAME}", xml.contains(expectedDbInclude))
            assertTrue("$name must include trueday_settings.preferences_pb", xml.contains(expectedPrefsInclude))
            assertFalse("$name must not include wildcard '.'", xml.contains("""path="." """))
            assertFalse("$name must not include wildcard '.'", xml.contains("""path="."/>"""))
            assertFalse("$name must not include WorkManager DB", xml.contains("""<include domain="database" path="androidx.work.workdb""""))
        }

        assertTrue(dataExtractionRules.contains("<cloud-backup>"))
        assertTrue(dataExtractionRules.contains("<device-transfer>"))

        // Verify Room uses TRUNCATE journal mode so Auto Backup restores a single consistent DB file
        val appModuleSrc = resolveProjectFile(
            "src/main/java/com/elisha/trueday/app/di/AppModule.kt",
            "app/src/main/java/com/elisha/trueday/app/di/AppModule.kt"
        ).readText()
        assertTrue(appModuleSrc.contains("RoomDatabase.JournalMode.TRUNCATE"))
        assertTrue(appModuleSrc.contains("MIGRATION_1_2"))
        assertTrue(appModuleSrc.contains("MIGRATION_2_3"))
    }

    @Test
    fun `privacy policy exists and matches actual app behavior honestly`() {
        val policyText = resolveProjectFile(
            "../PRIVACY_POLICY.md",
            "PRIVACY_POLICY.md"
        ).readText()

        assertTrue(policyText.contains("com.elisha.trueday.app"))
        assertTrue(policyText.contains("Android Auto Backup"))
        assertTrue(policyText.contains("trueday_offline.db"))
        assertTrue(policyText.contains("trueday_settings.preferences_pb"))
        assertTrue(policyText.contains("RECEIVE_BOOT_COMPLETED"))
        assertTrue(policyText.contains("on-device", ignoreCase = true))
        assertTrue(policyText.contains("Google Play Data Safety"))
        assertFalse(
            "Privacy policy must not claim data never leaves the device while Auto Backup is enabled",
            policyText.contains("your data never leaves your device", ignoreCase = true)
        )
    }
}

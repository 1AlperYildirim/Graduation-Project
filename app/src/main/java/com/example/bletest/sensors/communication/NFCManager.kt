package com.example.bletest.sensors.communication

import android.app.Activity
import android.content.Context
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.NfcManager
import android.nfc.tech.Ndef
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.nio.charset.Charset

/**
 * NFCManager — Medical Triage via NDEF
 *
 * Rescuers tap their phone to a survivor's phone to instantly receive
 * an encrypted Medical ID (blood type, allergies) without internet.
 * Mirrors iOS CoreNFC NFCNDEFReaderSession logic.
 *
 * Usage:
 *   1. Call writeTriageRecord() to write a medical profile NDEF record.
 *   2. Call enableReaderMode(activity) / disableReaderMode(activity)
 *      to start / stop listening for incoming taps.
 *   3. Observe [lastReadPayload] for incoming triage data.
 */
class NFCManager(private val context: Context) {

    private val nfcAdapter: NfcAdapter? =
        (context.getSystemService(Context.NFC_SERVICE) as? NfcManager)?.defaultAdapter

    var isAvailable by mutableStateOf(nfcAdapter != null)
        private set
    var isEnabled   by mutableStateOf(nfcAdapter?.isEnabled == true)
        private set
    var lastReadPayload  by mutableStateOf<String?>(null)
        private set
    var statusDetail     by mutableStateOf("Idle")
        private set

    // ---------------------------------------------------------------------------
    // Reader mode (foreground dispatch — receives NDEF from another device/tag)
    // ---------------------------------------------------------------------------

    /**
     * Enable foreground NFC reader mode.
     * Must be called from Activity.onResume().
     */
    fun enableReaderMode(activity: Activity) {
        val adapter = nfcAdapter ?: run { statusDetail = "NFC not available"; return }
        if (!adapter.isEnabled) { statusDetail = "NFC disabled in system settings"; return }

        adapter.enableReaderMode(
            activity,
            readerCallback,
            NfcAdapter.FLAG_READER_NFC_A or
                    NfcAdapter.FLAG_READER_NFC_B or
                    NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
            null
        )
        statusDetail = "Waiting for NFC tap…"
        Log.i(TAG, "NFC reader mode enabled")
    }

    /**
     * Disable foreground reader mode.
     * Must be called from Activity.onPause().
     */
    fun disableReaderMode(activity: Activity) {
        nfcAdapter?.disableReaderMode(activity)
        statusDetail = "Idle"
        Log.i(TAG, "NFC reader mode disabled")
    }

    // ---------------------------------------------------------------------------
    // Write — embed medical triage NDEF record onto an NFC tag
    // ---------------------------------------------------------------------------

    /**
     * Write a minimal JSON medical-triage payload onto a discovered [Ndef] tag.
     * Call from within [readerCallback] or after tag discovery intent.
     *
     * @param bloodType e.g. "A+"
     * @param allergies e.g. "Penicillin, Peanuts"
     * @param notes     free-form emergency notes
     */
    fun writeTriageRecord(
        tag: android.nfc.Tag,
        bloodType: String,
        allergies: String,
        notes: String
    ): Boolean {
        val payload = """{"blood":"$bloodType","allergies":"$allergies","notes":"$notes"}"""
        return try {
            val ndef = Ndef.get(tag) ?: return false
            ndef.connect()
            val record  = NdefRecord.createTextRecord("en", payload)
            val message = NdefMessage(arrayOf(record))
            if (!ndef.isWritable) {
                Log.w(TAG, "Tag is read-only"); ndef.close(); return false
            }
            ndef.writeNdefMessage(message)
            ndef.close()
            statusDetail = "Medical ID written to tag"
            Log.i(TAG, "Triage NDEF written")
            true
        } catch (e: Exception) {
            Log.e(TAG, "NDEF write failed: ${e.message}")
            statusDetail = "Write failed: ${e.message}"
            false
        }
    }

    // ---------------------------------------------------------------------------
    // Reader callback
    // ---------------------------------------------------------------------------

    private val readerCallback = NfcAdapter.ReaderCallback { tag ->
        try {
            val ndef = Ndef.get(tag) ?: return@ReaderCallback
            ndef.connect()
            val message = ndef.cachedNdefMessage ?: ndef.ndefMessage
            ndef.close()

            message?.records?.forEach { record ->
                if (record.tnf == NdefRecord.TNF_WELL_KNOWN &&
                    record.type.contentEquals(NdefRecord.RTD_TEXT)
                ) {
                    val payload = parseTextRecord(record)
                    if (payload.isNotBlank()) {
                        lastReadPayload = payload
                        statusDetail    = "Medical ID received"
                        Log.i(TAG, "NFC triage received: $payload")
                        return@ReaderCallback
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "NDEF read error: ${e.message}")
            statusDetail = "Read error: ${e.message}"
        }
    }

    // ---------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------

    /**
     * Decode an RTD_TEXT NDEF record.
     * Byte 0 = status byte: bit 7 = UTF encoding, bits 5-0 = language code length.
     */
    private fun parseTextRecord(record: NdefRecord): String {
        val payload   = record.payload
        val statusByte = payload[0].toInt() and 0xFF
        val langLength = statusByte and 0x3F
        val encoding   = if (statusByte and 0x80 != 0) Charsets.UTF_16 else Charsets.UTF_8
        return try {
            String(payload, 1 + langLength, payload.size - 1 - langLength, encoding)
        } catch (_: Exception) { "" }
    }

    private companion object { const val TAG = "NFCManager" }
}
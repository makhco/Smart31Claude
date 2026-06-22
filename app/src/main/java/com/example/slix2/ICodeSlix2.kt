package com.example.slix2

import android.nfc.tech.NfcV
import java.io.IOException

/**
 * Driver for NXP ICODE SLIX2 (ISO/IEC 15693, NFC Type 5) over Android [NfcV].
 *
 * Frame conventions — Android adds the 2-byte CRC automatically, so we never
 * append it, and the response we get back already has the CRC stripped:
 *
 *   Standard command :  flags, cmd, UID(8 bytes), params...
 *   NXP custom command: flags, cmd, 0x04 (mfr), UID(8 bytes), params...
 *
 * Response: byte 0 = response flags.
 *   (flags and 0x01) != 0  -> error,   byte 1 = error code.
 *   otherwise              -> success, remaining bytes are the payload.
 */
class ICodeSlix2(
    private val nfcV: NfcV,
    rawUid: ByteArray,
    private val log: (String) -> Unit
) {

    /**
     * Android returns the ISO15693 UID most-significant-byte first (starts with
     * 0xE0). Addressed commands need it least-significant-byte first on the
     * wire, so we reverse it. If addressed commands fail on your device with an
     * "error flag set" right away, flip [REVERSE_UID].
     */
    private val uidWire: ByteArray =
        if (REVERSE_UID) rawUid.reversedArray() else rawUid.copyOf()

    val uidHex: String = Hex.toHex(rawUid)

    companion object {
        const val REVERSE_UID = true

        // Request flags.
        const val FLAG_ADDR_HDR = 0x22   // addressed + high data rate (read / custom cmds)
        const val FLAG_WRITE    = 0x60   // option + addressed (write single block)

        // NXP manufacturer code.
        const val MFR_NXP = 0x04

        // Command codes.
        const val CMD_READ_SINGLE   = 0x20
        const val CMD_WRITE_SINGLE  = 0x21
        const val CMD_WRITE_DSFID   = 0x29
        const val CMD_GET_SYS_INFO  = 0x2B
        const val CMD_GET_RANDOM    = 0xB2
        const val CMD_PRESENT_PWD   = 0xB3
        const val CMD_WRITE_PWD     = 0xB4
        const val CMD_WRITE_ACCESS  = 0xB6  // "write access condition" / protect page
        const val CMD_PWD_PROTECT   = 0xBB  // "password protect"
    }

    class TagException(message: String) : IOException(message)

    // ------------------------------------------------------------------ //
    // Low level                                                          //
    // ------------------------------------------------------------------ //

    private fun transceive(frame: ByteArray): ByteArray {
        val resp = nfcV.transceive(frame) ?: throw TagException("No response from tag")
        if (resp.isEmpty()) throw TagException("Empty response from tag")
        if (resp[0].toInt() and 0x01 != 0) {
            val code = if (resp.size > 1) resp[1].toInt() and 0xFF else -1
            throw TagException("Tag returned error flag (error code 0x%02X)".format(code))
        }
        return resp
    }

    private fun frameStandard(flags: Int, cmd: Int, params: ByteArray): ByteArray {
        val out = ByteArray(2 + uidWire.size + params.size)
        out[0] = flags.toByte()
        out[1] = cmd.toByte()
        System.arraycopy(uidWire, 0, out, 2, uidWire.size)
        System.arraycopy(params, 0, out, 2 + uidWire.size, params.size)
        return out
    }

    private fun frameCustom(flags: Int, cmd: Int, params: ByteArray): ByteArray {
        val out = ByteArray(3 + uidWire.size + params.size)
        out[0] = flags.toByte()
        out[1] = cmd.toByte()
        out[2] = MFR_NXP.toByte()
        System.arraycopy(uidWire, 0, out, 3, uidWire.size)
        System.arraycopy(params, 0, out, 3 + uidWire.size, params.size)
        return out
    }

    // ------------------------------------------------------------------ //
    // Standard ISO 15693 commands                                        //
    // ------------------------------------------------------------------ //

    /** Get System Information (0x2B) — returned as raw hex, for diagnostics. */
    fun systemInfoHex(): String =
        Hex.toHex(transceive(frameStandard(FLAG_ADDR_HDR, CMD_GET_SYS_INFO, ByteArray(0))))

    /** Read Single Block (0x20): returns the 4 data bytes. */
    fun readBlock(block: Int): ByteArray {
        val resp = transceive(
            frameStandard(FLAG_ADDR_HDR, CMD_READ_SINGLE, byteArrayOf(block.toByte()))
        )
        if (resp.size < 5) throw TagException("Short read for block $block")
        return resp.copyOfRange(1, 5)
    }

    /** Write Single Block: 60 21 UID <block> <4 bytes>. */
    fun writeBlock(block: Int, data: ByteArray) {
        require(data.size == 4) { "Block data must be exactly 4 bytes" }
        val params = ByteArray(1 + 4)
        params[0] = block.toByte()
        System.arraycopy(data, 0, params, 1, 4)
        transceive(frameStandard(FLAG_WRITE, CMD_WRITE_SINGLE, params))
    }

    /** Write DSFID: 22 29 UID <dsfid>. */
    fun writeDsfid(dsfid: Int) {
        transceive(frameStandard(FLAG_ADDR_HDR, CMD_WRITE_DSFID, byteArrayOf(dsfid.toByte())))
    }

    // ------------------------------------------------------------------ //
    // NXP custom commands                                                //
    // ------------------------------------------------------------------ //

    /** Get Random Number: 22 B2 04 UID -> 2 random bytes. */
    fun getRandomNumber(): ByteArray {
        val resp = transceive(frameCustom(FLAG_ADDR_HDR, CMD_GET_RANDOM, ByteArray(0)))
        if (resp.size < 3) throw TagException("Short Get-Random-Number response")
        return byteArrayOf(resp[1], resp[2])
    }

    /**
     * Present Password: 22 B3 04 UID <pwd_id> <xor-key>.
     * Internally fetches a fresh random number and XORs the password per the
     * NXP scheme: x0=p0^r0, x1=p1^r1, x2=p2^r0, x3=p3^r1.
     */
    fun presentPassword(pwdId: Int, password: ByteArray) {
        require(password.size == 4) { "Password must be 4 bytes" }
        val rnd = getRandomNumber()
        val xored = xorPassword(password, rnd)
        val params = ByteArray(1 + 4)
        params[0] = pwdId.toByte()
        System.arraycopy(xored, 0, params, 1, 4)
        transceive(frameCustom(FLAG_ADDR_HDR, CMD_PRESENT_PWD, params))
    }

    /** Write Password: 22 B4 04 UID <pwd_id> <new key>. */
    fun writePassword(pwdId: Int, newKey: ByteArray) {
        require(newKey.size == 4) { "Key must be 4 bytes" }
        val params = ByteArray(1 + 4)
        params[0] = pwdId.toByte()
        System.arraycopy(newKey, 0, params, 1, 4)
        transceive(frameCustom(FLAG_ADDR_HDR, CMD_WRITE_PWD, params))
    }

    /** Write access condition (protect page): 22 B6 04 UID <p0> <p1>. */
    fun writeAccessCondition(p0: Int, p1: Int) {
        transceive(frameCustom(FLAG_ADDR_HDR, CMD_WRITE_ACCESS, byteArrayOf(p0.toByte(), p1.toByte())))
    }

    /** Password Protect: 22 BB 04 UID. */
    fun passwordProtect() {
        transceive(frameCustom(FLAG_ADDR_HDR, CMD_PWD_PROTECT, ByteArray(0)))
    }

    // ------------------------------------------------------------------ //
    // Helpers                                                            //
    // ------------------------------------------------------------------ //

    private fun xorPassword(pwd: ByteArray, rnd: ByteArray): ByteArray {
        val r0 = rnd[0].toInt()
        val r1 = rnd[1].toInt()
        return byteArrayOf(
            (pwd[0].toInt() xor r0).toByte(),
            (pwd[1].toInt() xor r1).toByte(),
            (pwd[2].toInt() xor r0).toByte(),
            (pwd[3].toInt() xor r1).toByte()
        )
    }
}

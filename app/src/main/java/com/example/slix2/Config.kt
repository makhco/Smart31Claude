package com.example.slix2

/**
 * Central configuration for the ICODE SLIX2 personalisation.
 *
 * Everything that is "data" (block contents, keys, fuse parameters, password
 * identifiers, behaviour toggles) lives here so you can adjust it in one place.
 */
object Config {

    // ----------------------------------------------------------------------
    // Keys (4 bytes each).
    // ----------------------------------------------------------------------
    val READ_KEY: ByteArray = Hex.parse("CF8B1B78")   // new read  key
    val WRITE_KEY: ByteArray = Hex.parse("F1B32A1D")  // new write key
    val DEFAULT_KEY: ByteArray = Hex.parse("00000000") // factory default

    // ----------------------------------------------------------------------
    // Password identifiers used in PRESENT/WRITE PASSWORD (<pwd_id>).
    // NXP standard mapping: 0x01 = Read, 0x02 = Write,
    // 0x04 = Privacy, 0x08 = Destroy, 0x10 = EAS/AFI.
    // ----------------------------------------------------------------------
    const val PWD_ID_READ: Int = 0x01
    const val PWD_ID_WRITE: Int = 0x02

    // ----------------------------------------------------------------------
    // Blocks to write (block number -> 4 bytes). Order is preserved.
    // Blocks 5..47 are intentionally NOT written.
    // ----------------------------------------------------------------------
    val BLOCKS: Map<Int, ByteArray> = linkedMapOf(
        0  to Hex.parse("43545633"),
        1  to Hex.parse("32323032"),
        2  to Hex.parse("38303731"),
        3  to Hex.parse("4D530100"),
        4  to Hex.parse("0903FA00"),
        48 to Hex.parse("243AA753"),
        49 to Hex.parse("34E5001D"),
        50 to Hex.parse("E83C3EBC"),
        51 to Hex.parse("0CB45089"),
        52 to Hex.parse("554960A4"),
        53 to Hex.parse("8DD2A161"),
        54 to Hex.parse("57916A28"),
        55 to Hex.parse("CCBCA88D"),
        56 to Hex.parse("6AB78B79"),
        57 to Hex.parse("3A3E7722"),
        58 to Hex.parse("80545140"),
        59 to Hex.parse("A2E1E6F0"),
        60 to Hex.parse("92E266C2"),
        61 to Hex.parse("881A2DDB"),
        62 to Hex.parse("7D2FFDBE"),
        63 to Hex.parse("590B96F6")
    )

    // ----------------------------------------------------------------------
    // Fuse / lock step parameters.
    // ----------------------------------------------------------------------
    // Write access condition: 22 B6 04 UID 00 11
    const val ACCESS_COND_P0: Int = 0x00
    const val ACCESS_COND_P1: Int = 0x11
    // Write DSFID: 22 29 UID 03
    const val DSFID: Int = 0x03

    // ----------------------------------------------------------------------
    // Behaviour toggles.
    // ----------------------------------------------------------------------
    // On a virgin tag the current password is the default. WRITE PASSWORD
    // requires the matching password to be presented first, so we present the
    // default before writing the new one. Leave true unless your datasheet
    // flow differs.
    const val PRESENT_BEFORE_WRITE_KEY: Boolean = true
}

package com.example.slix2

/**
 * The two high-level workflows. Each step throws [ICodeSlix2.TagException] on
 * failure, which aborts the flow and surfaces in the log.
 */
object Flows {

    /**
     * PROVISION (Provision tab):
     *   1. write blocks 0..4 and 48..63
     *   2. read them back and verify
     *   3. change READ key  (default -> CF8B1B78)
     *   4. change WRITE key (default -> F1B32A1D)
     *   5. verify the new keys
     *   6. lock: write access condition (00 11) + password protect + write DSFID (03)
     *
     * WARNING: step 6 is intended to be irreversible. Only the Recovery tab can
     * undo a tag, and only BEFORE the fuse bits are set.
     */
    fun provision(slix: ICodeSlix2, log: (String) -> Unit): Boolean {
        log("UID: ${slix.uidHex}")
        runCatching { log("SysInfo: ${slix.systemInfoHex()}") }

        log("— Writing ${Config.BLOCKS.size} blocks —")
        for ((block, data) in Config.BLOCKS) {
            slix.writeBlock(block, data)
            log("   wrote block %02d = %s".format(block, Hex.toHex(data)))
        }

        log("— Verifying blocks —")
        for ((block, data) in Config.BLOCKS) {
            val read = slix.readBlock(block)
            if (!read.contentEquals(data)) {
                log("   MISMATCH block %02d: got %s expected %s"
                    .format(block, Hex.toHex(read), Hex.toHex(data)))
                throw ICodeSlix2.TagException("Block $block verification failed")
            }
            log("   ok block %02d".format(block))
        }

        log("— Changing READ key —")
        if (Config.PRESENT_BEFORE_WRITE_KEY) {
            slix.presentPassword(Config.PWD_ID_READ, Config.DEFAULT_KEY)
        }
        slix.writePassword(Config.PWD_ID_READ, Config.READ_KEY)
        log("   read key set")

        log("— Changing WRITE key —")
        if (Config.PRESENT_BEFORE_WRITE_KEY) {
            slix.presentPassword(Config.PWD_ID_WRITE, Config.DEFAULT_KEY)
        }
        slix.writePassword(Config.PWD_ID_WRITE, Config.WRITE_KEY)
        log("   write key set")

        log("— Verifying new keys —")
        slix.presentPassword(Config.PWD_ID_READ, Config.READ_KEY)
        // Presenting the write key last also authenticates us for the lock step.
        slix.presentPassword(Config.PWD_ID_WRITE, Config.WRITE_KEY)
        log("   keys verified")

        log("— Locking (fuse bits) —")
        slix.writeAccessCondition(Config.ACCESS_COND_P0, Config.ACCESS_COND_P1)
        log("   access condition set (%02X %02X)"
            .format(Config.ACCESS_COND_P0, Config.ACCESS_COND_P1))
        slix.passwordProtect()
        log("   password protect enabled")
        slix.writeDsfid(Config.DSFID)
        log("   DSFID written (%02X)".format(Config.DSFID))

        log(">>> PROVISIONING COMPLETE")
        return true
    }

    /**
     * RECOVERY (Recovery tab):
     * For tags whose blocks were written and whose keys were changed to the new
     * read/write keys, but whose fuse bits are NOT set. Authentication uses the
     * NEW keys; afterwards both keys are reset to the factory default.
     */
    fun recovery(slix: ICodeSlix2, log: (String) -> Unit): Boolean {
        log("UID: ${slix.uidHex}")

        log("— Resetting READ key to default —")
        slix.presentPassword(Config.PWD_ID_READ, Config.READ_KEY)
        slix.writePassword(Config.PWD_ID_READ, Config.DEFAULT_KEY)
        log("   read key reset")

        log("— Resetting WRITE key to default —")
        slix.presentPassword(Config.PWD_ID_WRITE, Config.WRITE_KEY)
        slix.writePassword(Config.PWD_ID_WRITE, Config.DEFAULT_KEY)
        log("   write key reset")

        log("— Verifying defaults —")
        slix.presentPassword(Config.PWD_ID_READ, Config.DEFAULT_KEY)
        slix.presentPassword(Config.PWD_ID_WRITE, Config.DEFAULT_KEY)
        log("   defaults verified")

        log(">>> RECOVERY COMPLETE")
        return true
    }
}

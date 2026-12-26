package app.template.patches.justplayer

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation.MatchAfterImmediately
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.patch
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction

private val COMPATIBILITY_JUST_PLAYER_VORBIS_ART = Compatibility(
    name = "Just (Video) Player",
    packageName = "com.brouken.player",
    apkFileType = ApkFileType.APK,
    appIconColor = 0x1A1A1A, // Cosmetic only, change to taste.
    targets = listOf(
        // Matches on a string literal and on framework types, never on obfuscated names.
        AppTarget(version = null, isExperimental = true)
    )
)

/**
 * media3's VorbisUtil.parseVorbisComments(List<String>): static, takes the raw "KEY=VALUE" comments.
 * It checks `key.equals("METADATA_BLOCK_PICTURE")` to turn embedded cover art into a picture.
 * Instruction 0 is that string literal, instruction 1 the String.equals call right after it.
 */
private object VorbisPictureKeyFingerprint : Fingerprint(
    parameters = listOf("Ljava/util/List;"),
    filters = listOf(
        string("METADATA_BLOCK_PICTURE"),
        methodCall(
            definingClass = "Ljava/lang/String;",
            name = "equals",
            parameters = listOf("Ljava/lang/Object;"),
            returnType = "Z",
            opcode = Opcode.INVOKE_VIRTUAL,
            location = MatchAfterImmediately()
        )
    )
)

@Suppress("unused")
val vorbisCoverArtPatch = patch(
    name = "Fix Vorbis cover art with lowercase tags",
    description = "Vorbis comment names are case-insensitive, but the player only recognises the " +
        "cover art tag (METADATA_BLOCK_PICTURE) in capitals. Files tagged \"metadata_block_picture\" " +
        "(lowercase) showed no cover art. Makes that comparison ignore case.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_JUST_PLAYER_VORBIS_ART)

    execute {
        val match = VorbisPictureKeyFingerprint.instructionMatches[1]
        val args = match.getInstruction<FiveRegisterInstruction>()

        // Same two registers (key, literal), same shape: only the method differs.
        VorbisPictureKeyFingerprint.method.replaceInstruction(
            match.index,
            "invoke-virtual {v${args.registerC}, v${args.registerD}}, " +
                "Ljava/lang/String;->equalsIgnoreCase(Ljava/lang/String;)Z"
        )
    }
}

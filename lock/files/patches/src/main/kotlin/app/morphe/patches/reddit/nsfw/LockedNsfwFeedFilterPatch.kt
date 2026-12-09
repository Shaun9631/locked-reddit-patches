/*
 * Part of Shaun's Locked Patches, a modified build of Morphe Patches.
 * https://github.com/Shaun9631/locked-reddit-patches
 *
 * Uses the same hooks as Morphe's Keyword filters patch.
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */
package app.morphe.patches.reddit.nsfw

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patches.reddit.ad.ListingFingerprint
import app.morphe.patches.reddit.layout.flair.FeedElementProcessorFingerprint
import app.morphe.patches.reddit.layout.keywordfilter.FeedElementGetLinkIdFingerprint
import app.morphe.patches.reddit.misc.extension.sharedExtensionPatch
import app.morphe.patches.reddit.shared.Constants.COMPATIBILITY_REDDIT
import app.morphe.patches.reddit.shared.LinkConstructorFingerprint
import app.morphe.util.indexOfFirstInstructionReversedOrThrow
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction

private const val EXTENSION_CLASS =
    "Lapp/morphe/extension/reddit/patches/LockedNsfwFeedFilterPatch;"
private const val FEED_ELEMENT_INTERFACE =
    $$"Lapp/morphe/extension/reddit/patches/LockedNsfwFeedFilterPatch$FeedElement;"

/**
 * Removes every post tagged NSFW from all feeds. Unnamed, so it cannot be unticked,
 * and applied by the settings patch that nearly every Reddit patch depends on.
 */
internal val lockedNsfwFeedFilterPatch = patch(
    description = "Removes every post tagged NSFW from all feeds."
) {
    compatibleWith(COMPATIBILITY_REDDIT)

    dependsOn(sharedExtensionPatch)

    execute {
        // Old feeds.
        ListingFingerprint.let {
            val childrenMatch = it.instructionMatches.first()
            val childrenRegister = childrenMatch.getInstruction<TwoRegisterInstruction>().registerA

            it.method.addInstructions(
                childrenMatch.index,
                """
                    invoke-static { v$childrenRegister }, $EXTENSION_CLASS->filterLinks(Ljava/util/List;)Ljava/util/List;
                    move-result-object v$childrenRegister
                """
            )
        }

        // Modern feeds.
        FeedElementProcessorFingerprint.method.addInstructions(
            0,
            """
                invoke-static/range { p2 .. p2 }, $EXTENSION_CLASS->filterFeedElements(Ljava/util/List;)Ljava/util/List;
                move-result-object p2
            """
        )

        // Remember which posts are NSFW when Reddit creates their post models.
        LinkConstructorFingerprint.method.apply {
            addInstruction(
                indexOfFirstInstructionReversedOrThrow(Opcode.RETURN_VOID),
                "invoke-static/range { p0 .. p0 }, $EXTENSION_CLASS->setLink(Lcom/reddit/domain/model/Link;)V"
            )
        }

        // The base class of all feed elements has a public link id method.
        FeedElementGetLinkIdFingerprint.classDef.interfaces.add(FEED_ELEMENT_INTERFACE)
    }
}

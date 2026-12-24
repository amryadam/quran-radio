// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

import androidx.lifecycle.ViewModel
import app.quranradio.R
import app.quranradio.text.RadioTexts
import app.quranradio.update.UpdateProblem
import app.quranradio.update.UpdateState
import app.quranradio.update.UpdateStep
import app.quranradio.update.Updates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Without a repository `state` is null, and the card shows only the version. */
fun updateCard(state: UpdateState?, version: String, texts: RadioTexts): UpdateCard {
    val installed = texts.format(R.string.version, version)
    val new = state?.found?.versionName.orEmpty()
    val problem = state?.problem
    fun card(title: String, line: String?, tap: UpdateTap?, strong: Boolean = false, progress: Float? = null) = UpdateCard(
        title, line,
        notes = state?.found?.let { if (texts.rightToLeft) it.notesArabic else it.notesEnglish }?.ifBlank { null },
        progress = progress, tap = tap, strong = strong, showHelp = problem == UpdateProblem.NOT_ALLOWED,
    )
    if (problem == UpdateProblem.NO_ANSWER) {
        return card(texts[R.string.check_failed], texts[R.string.check_internet], UpdateTap.CHECK)
    }
    return when (state?.step) {
        null -> card(installed, null, null)
        UpdateStep.NEVER_CHECKED -> card(installed, texts[R.string.never_checked], UpdateTap.CHECK)
        UpdateStep.CURRENT -> card(texts[R.string.up_to_date], installed, UpdateTap.CHECK)
        UpdateStep.CHECKING -> card(texts[R.string.checking], installed, null)
        UpdateStep.AVAILABLE -> card(
            texts.format(if (problem == UpdateProblem.WRONG_FILE) R.string.file_refused else R.string.update_to, new),
            when (problem) {
                UpdateProblem.DOWNLOAD_BROKE -> texts[R.string.download_broke]
                UpdateProblem.WRONG_FILE -> texts[R.string.file_deleted]
                UpdateProblem.NO_SPACE -> texts[R.string.no_space]
                else -> texts.format(R.string.from_github, texts.data(state.found!!.size))
            },
            // The same file would be wrong again. A new check may find a corrected release.
            if (problem == UpdateProblem.WRONG_FILE) UpdateTap.CHECK else UpdateTap.DOWNLOAD,
            strong = problem != UpdateProblem.WRONG_FILE,
        )
        UpdateStep.DOWNLOADING -> card(
            texts.format(R.string.downloading, new), texts.progress(state.bytes, state.found!!.size), UpdateTap.CANCEL,
            progress = state.bytes.toFloat() / state.found.size,
        )
        UpdateStep.READY -> card(
            texts.format(if (problem == null) R.string.update_ready else R.string.not_installed, new),
            texts[
                when (problem) {
                    UpdateProblem.NOT_ALLOWED -> R.string.car_blocks_installing
                    UpdateProblem.NO_SPACE -> R.string.no_space
                    UpdateProblem.NOT_INSTALLED -> R.string.car_refused
                    else -> R.string.install_when_parked
                }
            ],
            UpdateTap.INSTALL, strong = true,
        )
        UpdateStep.INSTALLING -> card(
            texts.format(R.string.installing, new), texts[R.string.confirm_on_screen].takeIf { state.androidAsks },
            UpdateTap.CANCEL.takeIf { state.androidAsks },
        )
    }
}

/** `updates` is null while no repository is set. */
class UpdateViewModel(private val updates: Updates?) : ViewModel() {
    val uiState: StateFlow<UpdateState?> = updates?.state ?: MutableStateFlow(null)

    fun onTap(tap: UpdateTap) {
        when (tap) {
            UpdateTap.CHECK -> updates?.checkNow()
            UpdateTap.DOWNLOAD -> updates?.download()
            UpdateTap.CANCEL -> updates?.cancel()
            UpdateTap.INSTALL -> updates?.install()
        }
    }
}

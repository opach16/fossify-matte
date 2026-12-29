package org.fossify.filemanager.dialogs

import androidx.appcompat.app.AlertDialog
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.isAValidFilename
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.commons.extensions.showKeyboard
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.value
import org.fossify.filemanager.R
import org.fossify.filemanager.activities.SimpleActivity
import org.fossify.filemanager.databinding.DialogCreateNewBinding

/** Asks for the name of a new document, or for a new name of [oldName]. */
class DocumentNameDialog(activity: SimpleActivity, oldName: String?, callback: (name: String, isDirectory: Boolean) -> Unit) {
    init {
        val binding = DialogCreateNewBinding.inflate(activity.layoutInflater)
        binding.itemTitle.setText(oldName.orEmpty())
        binding.dialogRadioGroup.beVisibleIf(oldName == null)
        activity.getAlertDialogBuilder()
            .setPositiveButton(R.string.ok, null)
            .setNegativeButton(R.string.cancel, null)
            .apply {
                activity.setupDialogStuff(binding.root, this, if (oldName == null) R.string.create_new else R.string.rename) { dialog ->
                    dialog.showKeyboard(binding.itemTitle)
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val name = binding.itemTitle.value
                        when {
                            name.isEmpty() -> activity.toast(R.string.empty_name)
                            !name.isAValidFilename() -> activity.toast(R.string.invalid_name)
                            else -> {
                                dialog.dismiss()
                                if (name != oldName) {
                                    callback(name, binding.dialogRadioGroup.checkedRadioButtonId == R.id.dialog_radio_directory)
                                }
                            }
                        }
                    }
                }
            }
    }
}

package org.ciploDown

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.TextView
import io.noties.markwon.Markwon
import io.noties.markwon.ext.tables.TablePlugin


@SuppressLint("InflateParams")
fun messageDialog(
    context: Context,
    title: String,
    message: String,
    action: (() -> Unit)? = null
){
    val markwon = Markwon.builder(context)
        .usePlugin(TablePlugin.create(context))
        .build()
    val inflater = LayoutInflater.from(context)
    val view = inflater.inflate(R.layout.dialog_message, null)
    val btnClose = view.findViewById<ImageButton>(R.id.btn_close)
    val textTitle = view.findViewById<TextView>(R.id.text_title)
    val textArgument = view.findViewById<TextView>(R.id.text_argument)

    val builder = android.app.AlertDialog.Builder(context, R.style.DialogTransparent1)
    builder.setView(view)
    val dialog = builder.create()
    dialog.window.let {
        val layoutParams = it?.attributes
        layoutParams?.width = WindowManager.LayoutParams.MATCH_PARENT
        layoutParams?.height =
            WindowManager.LayoutParams.WRAP_CONTENT
        it?.attributes = layoutParams
    }
    dialog.setCancelable(false)
    dialog.setCanceledOnTouchOutside(false)
    textTitle.text = title
    markwon.setMarkdown(textArgument, message)
    btnClose.setOnClickListener {
        dialog.dismiss()
        action?.invoke()
    }
    dialog.show()
}
package org.ciploDown

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

object AppSettings {
    private fun getSharedPreferences(context: Context): SharedPreferences {
        return context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
    }
    fun setFirstRun(context: Context, value: Boolean) {
        getSharedPreferences(context).edit { putBoolean(Constants.KEY_FIRST_RUN, value) }
    }
    fun isFirstRun(context: Context): Boolean {
        return getSharedPreferences(context).getBoolean(Constants.KEY_FIRST_RUN, true)
    }
}
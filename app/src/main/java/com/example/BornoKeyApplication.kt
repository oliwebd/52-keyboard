package com.example

import android.app.Application
import com.example.data.clipboard.ClipboardHistoryRepository
import com.example.data.db.BornoDatabase
import com.example.data.prefs.KeyboardPreferencesRepository
import com.example.data.repository.PersonalDictionaryRepository
import com.example.data.repository.PhraseRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BornoKeyApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: BornoDatabase by lazy { BornoDatabase.getInstance(this) }
    val phraseRepository: PhraseRepository by lazy { PhraseRepository(database.customPhraseDao()) }
    val personalDictionaryRepository: PersonalDictionaryRepository by lazy {
        PersonalDictionaryRepository(database.personalDictionaryDao(), database.customPhraseDao())
    }
    val preferencesRepository: KeyboardPreferencesRepository by lazy {
        KeyboardPreferencesRepository(this)
    }
    val clipboardRepository: ClipboardHistoryRepository by lazy {
        ClipboardHistoryRepository(this, database.clipboardClipDao())
    }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            phraseRepository.ensureSeeded()
        }
    }
}

package com.makd.afinity.ui.reader.epub

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.makd.afinity.ui.theme.AFinityTheme
import dagger.hilt.android.AndroidEntryPoint
import java.util.UUID
import org.readium.r2.navigator.epub.EpubNavigatorFragment

@AndroidEntryPoint
class EpubReaderActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        supportFragmentManager.fragmentFactory = EpubNavigatorFragment.createDummyFactory()
        super.onCreate(savedInstanceState)
        if (
            savedInstanceState != null ||
                intent.getStringExtra(EpubReaderViewModel.EXTRA_ITEM_ID) == null
        ) {
            finish()
            return
        }
        enableEdgeToEdge()
        setContent {
            AFinityTheme {
                EpubReaderScreen(
                    onBack = ::finish,
                    onOpenBook = { next ->
                        startActivity(EpubReaderActivity.intent(this, next.id))
                        finish()
                    },
                )
            }
        }
    }

    companion object {
        fun intent(context: Context, itemId: UUID): Intent =
            Intent(context, EpubReaderActivity::class.java)
                .putExtra(EpubReaderViewModel.EXTRA_ITEM_ID, itemId.toString())
    }
}

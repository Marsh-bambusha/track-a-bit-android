package dev.track

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Rule
import org.junit.Test

class LaunchTest {
    @get:Rule val compose=createAndroidComposeRule<MainActivity>()
    @Test fun opensRealDiary() {
        compose.waitUntil(20000) {
            compose.onAllNodesWithText("TRACK A BIT").fetchSemanticsNodes().isNotEmpty()
        }
        if(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("live")=="true") {
            val repo=dev.track.data.Repository(
                dagger.hilt.android.EntryPointAccessors.fromApplication(compose.activity.application,Services::class.java).diary(),
                Wiring.api(),Wiring.indianFoods(compose.activity.application))
            kotlinx.coroutines.runBlocking {
                val query = androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("query") ?: "oats"
                check(repo.search(query).getOrThrow().isNotEmpty())
            }
        }
    }
}

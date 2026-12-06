package app.podstash.core.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import app.podstash.core.data.db.PodstashDatabase
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Schema/migration safety net (ARCHITECTURE.md §3). For every exported schema version, the database created
 * from that JSON must migrate to the current version and validate. With only v1 today this checks that the
 * exported schema matches the entities; each new version adds a migration and gets covered automatically.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class MigrationTest {
    private val name = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), PodstashDatabase::class.java)

    private val currentVersion = 1

    @Test fun `exported schema exists for the current version`() {
        assertThat(File("schemas/${PodstashDatabase::class.java.name}/$currentVersion.json").exists()).isTrue()
    }

    @Test fun `every version migrates to the current one and validates`() {
        for (from in 1..currentVersion) {
            helper.createDatabase(name, from).close()
            helper.runMigrationsAndValidate(name, currentVersion, true, *PodstashDatabase.MIGRATIONS).close()
            ApplicationProvider.getApplicationContext<android.content.Context>().deleteDatabase(name)
        }
    }

    @Test fun `database opens with the registered migrations`() {
        val db =
            Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PodstashDatabase::class.java, name)
                .addMigrations(*PodstashDatabase.MIGRATIONS)
                .allowMainThreadQueries()
                .build()
        db.openHelper.writableDatabase.version.let { assertThat(it).isEqualTo(currentVersion) }
        db.close()
    }
}

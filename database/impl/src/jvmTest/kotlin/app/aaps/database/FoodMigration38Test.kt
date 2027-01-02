package app.aaps.database

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import app.aaps.database.di.databaseMigrations
import app.aaps.database.entities.TABLE_FOODS
import com.google.common.truth.Truth.assertThat
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test

/**
 * The 37 to 38 migration adds the column `favorite` to the foods table. The old foods keep all their
 * values and have no star.
 *
 * Run on the JVM with the bundled SQLite, like `FoodMigration37Test`. The table is created as `37.json`
 * declares it.
 */
class FoodMigration38Test {

    private val directory = createTempDirectory("aaps-food-migration-38-test")
    private val connection: SQLiteConnection = BundledSQLiteDriver().open("$directory/aaps.db")

    @AfterTest
    fun tearDown() {
        connection.close()
        directory.toFile().deleteRecursively()
    }

    @Test
    fun `an old food keeps its values and has no star`() {
        createV37Table()
        connection.execSQL(
            "INSERT INTO `$TABLE_FOODS` (id, version, dateCreated, isValid, referenceId, name, category, subCategory, portion, carbs, fat, " +
                "protein, energy, unit, gi, barcode, image, note, fiber, sugars, nightscoutId) " +
                "VALUES (1, 0, 0, 1, NULL, 'Chocolate', 'Sweet', NULL, 100.0, 57.5, 31.0, 6.3, 2252.4, 'g', NULL, '3017620422003', " +
                "'https://example.org/c.jpg', 'for sport', 3.4, 56.3, 'ns-1')"
        )

        migrate37to38()

        connection.prepare("SELECT name, carbs, barcode, note, fiber, sugars, nightscoutId, favorite FROM `$TABLE_FOODS`").use { s ->
            check(s.step())
            assertThat(s.getText(0)).isEqualTo("Chocolate")
            assertThat(s.getDouble(1)).isEqualTo(57.5)
            assertThat(s.getText(2)).isEqualTo("3017620422003")
            assertThat(s.getText(3)).isEqualTo("for sport")
            assertThat(s.getDouble(4)).isEqualTo(3.4)
            assertThat(s.getDouble(5)).isEqualTo(56.3)
            assertThat(s.getText(6)).isEqualTo("ns-1")
            assertThat(s.getLong(7)).isEqualTo(0L)
        }
    }

    @Test
    fun `a food can get a star after the migration`() {
        createV37Table()
        connection.execSQL(
            "INSERT INTO `$TABLE_FOODS` (id, version, dateCreated, isValid, name, portion, carbs, unit) VALUES (1, 0, 0, 1, 'Apple', 100.0, 12.0, 'g')"
        )

        migrate37to38()
        connection.execSQL("UPDATE `$TABLE_FOODS` SET favorite = 1 WHERE id = 1")

        connection.prepare("SELECT favorite FROM `$TABLE_FOODS`").use { s ->
            check(s.step())
            assertThat(s.getLong(0)).isEqualTo(1L)
        }
    }

    private fun migrate37to38() =
        databaseMigrations.single { it.startVersion == 37 && it.endVersion == 38 }.migrate(connection)

    /** The table as `37.json` declares it. */
    private fun createV37Table() {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `$TABLE_FOODS` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `version` INTEGER NOT NULL, " +
                "`dateCreated` INTEGER NOT NULL, `isValid` INTEGER NOT NULL, `referenceId` INTEGER, `name` TEXT NOT NULL, `category` TEXT, " +
                "`subCategory` TEXT, `portion` REAL NOT NULL, `carbs` REAL NOT NULL, `fat` REAL, `protein` REAL, `energy` REAL, " +
                "`unit` TEXT NOT NULL, `gi` INTEGER, `barcode` TEXT, `image` TEXT, `note` TEXT, `fiber` REAL, `sugars` REAL, " +
                "`nightscoutSystemId` TEXT, `nightscoutId` TEXT, `pumpType` TEXT, `pumpSerial` TEXT, `temporaryId` INTEGER, `pumpId` INTEGER, " +
                "`startId` INTEGER, `endId` INTEGER, " +
                "FOREIGN KEY(`referenceId`) REFERENCES `foods`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )"
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_foods_nightscoutId` ON `$TABLE_FOODS` (`nightscoutId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_foods_referenceId` ON `$TABLE_FOODS` (`referenceId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_foods_barcode` ON `$TABLE_FOODS` (`barcode`)")
    }
}

package com.hortusapp.hortuslogbook

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object DatabaseMigrations {

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS seeds (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL,
                    variety TEXT,
                    notes TEXT
                )
            """)
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS seeds_new (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL,
                    variety TEXT,
                    sowing_start INTEGER,
                    sowing_end INTEGER,
                    harvest_start INTEGER,
                    harvest_end INTEGER,
                    sync_to_calendar INTEGER NOT NULL DEFAULT 0,
                    notes TEXT
                )
            """)

            // Copier les données existantes
            db.execSQL("""
                INSERT INTO seeds_new (id, name, variety, notes)
                SELECT id, name, variety, notes FROM seeds
            """)

            // Supprimer l'ancienne table
            db.execSQL("DROP TABLE seeds")

            // Renommer la nouvelle table
            db.execSQL("ALTER TABLE seeds_new RENAME TO seeds")
        }
    }

    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS perennials (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL,
                    variety TEXT,
                    type TEXT NOT NULL,
                    flowering_start INTEGER,
                    flowering_end INTEGER,
                    harvest_start INTEGER,
                    harvest_end INTEGER,
                    multiplication_start INTEGER,
                    multiplication_end INTEGER,
                    multiplication_method TEXT,
                    sync_to_calendar INTEGER NOT NULL DEFAULT 0,
                    notes TEXT
                )
            """)
        }
    }

    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Sauvegarde des données seeds existantes
            db.execSQL("ALTER TABLE seeds RENAME TO seeds_old")

            // Création de la nouvelle table seeds
            db.execSQL("""
                CREATE TABLE seeds (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL,
                    variety TEXT,
                    category TEXT NOT NULL DEFAULT 'Légume',
                    sowing_start INTEGER,
                    sowing_end INTEGER,
                    flowering_start INTEGER,
                    flowering_end INTEGER,
                    harvest_start INTEGER,
                    harvest_end INTEGER,
                    sync_to_calendar INTEGER NOT NULL DEFAULT 0,
                    notes TEXT
                )
            """)

            // Migration des données seeds
            db.execSQL("""
                INSERT INTO seeds (
                    id, name, variety, category, sowing_start, sowing_end,
                    harvest_start, harvest_end, sync_to_calendar, notes
                )
                SELECT
                    id, name, variety, 'Légume', sowing_start, sowing_end,
                    harvest_start, harvest_end, sync_to_calendar, notes
                FROM seeds_old
            """)

            // Suppression de l'ancienne table seeds
            db.execSQL("DROP TABLE seeds_old")

            // Suppression et recréation de la table perennials avec la nouvelle structure
            db.execSQL("DROP TABLE IF EXISTS perennials")
            db.execSQL("""
                CREATE TABLE perennials (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL,
                    variety TEXT,
                    type TEXT NOT NULL,
                    flowering_start INTEGER,
                    flowering_end INTEGER,
                    harvest_start INTEGER,
                    harvest_end INTEGER,
                    pruning_start INTEGER,
                    pruning_end INTEGER,
                    multiplication_start INTEGER,
                    multiplication_end INTEGER,
                    multiplication_method TEXT,
                    sync_to_calendar INTEGER NOT NULL DEFAULT 0,
                    notes TEXT
                )
            """)
        }
    }

    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Ajout de la colonne photo_path aux tables seeds et perennials
            db.execSQL("""
                ALTER TABLE seeds
                ADD COLUMN photo_path TEXT DEFAULT NULL
            """)

            db.execSQL("""
                ALTER TABLE perennials
                ADD COLUMN photo_path TEXT DEFAULT NULL
            """)
        }
    }

    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.beginTransaction()
            try {
                // 1. Migration des SEEDS (Semences)
                // 1.1 Création de la nouvelle table seeds
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS seeds_temp (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        category TEXT NOT NULL DEFAULT 'Non catégorisé',
                        name TEXT NOT NULL,
                        variety TEXT DEFAULT NULL,
                        periods TEXT NOT NULL DEFAULT '[]',
                        sync_to_calendar INTEGER NOT NULL DEFAULT 0,
                        photo_path TEXT DEFAULT NULL,
                        notes TEXT DEFAULT NULL
                    )
                """)

                // 1.2 Migration des données seeds
                db.execSQL("""
                    INSERT INTO seeds_temp
                    SELECT
                        id,
                        COALESCE(category, 'Non catégorisé'),
                        name,
                        variety,
                        COALESCE(
                            json_array(
                                CASE
                                    WHEN sowing_start IS NOT NULL
                                    THEN json_object(
                                        'type', 'SOWING',
                                        'startDate', sowing_start,
                                        'endDate', COALESCE(sowing_end, sowing_start)
                                    )
                                END,
                                CASE
                                    WHEN flowering_start IS NOT NULL
                                    THEN json_object(
                                        'type', 'FLOWERING',
                                        'startDate', flowering_start,
                                        'endDate', COALESCE(flowering_end, flowering_start)
                                    )
                                END,
                                CASE
                                    WHEN harvest_start IS NOT NULL
                                    THEN json_object(
                                        'type', 'HARVEST',
                                        'startDate', harvest_start,
                                        'endDate', COALESCE(harvest_end, harvest_start)
                                    )
                                END
                            ),
                            '[]'
                        ),
                        COALESCE(sync_to_calendar, 0),
                        photo_path,
                        notes
                    FROM seeds
                """)

                // 2. Migration des PERENNIALS (Vivaces)
                // 2.1 Création de la nouvelle table perennials
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS perennials_temp (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        variety TEXT DEFAULT NULL,
                        type TEXT NOT NULL,
                        periods TEXT NOT NULL DEFAULT '[]',
                        multiplication_method TEXT DEFAULT NULL,
                        sync_to_calendar INTEGER NOT NULL DEFAULT 0,
                        photo_path TEXT DEFAULT NULL,
                        notes TEXT DEFAULT NULL
                    )
                """)

                // 2.2 Migration des données perennials
                db.execSQL("""
                    INSERT INTO perennials_temp
                    SELECT
                        id,
                        name,
                        variety,
                        type,
                        COALESCE(
                            json_array(
                                CASE
                                    WHEN flowering_start IS NOT NULL
                                    THEN json_object(
                                        'type', 'FLOWERING',
                                        'startDate', flowering_start,
                                        'endDate', COALESCE(flowering_end, flowering_start)
                                    )
                                END,
                                CASE
                                    WHEN harvest_start IS NOT NULL
                                    THEN json_object(
                                        'type', 'HARVEST',
                                        'startDate', harvest_start,
                                        'endDate', COALESCE(harvest_end, harvest_start)
                                    )
                                END,
                                CASE
                                    WHEN pruning_start IS NOT NULL
                                    THEN json_object(
                                        'type', 'PRUNING',
                                        'startDate', pruning_start,
                                        'endDate', COALESCE(pruning_end, pruning_start)
                                    )
                                END,
                                CASE
                                    WHEN multiplication_start IS NOT NULL
                                    THEN json_object(
                                        'type', 'MULTIPLICATION',
                                        'startDate', multiplication_start,
                                        'endDate', COALESCE(multiplication_end, multiplication_start)
                                    )
                                END
                            ),
                            '[]'
                        ),
                        multiplication_method,
                        COALESCE(sync_to_calendar, 0),
                        photo_path,
                        notes
                    FROM perennials
                """)

                // 3. Finalisation
                // 3.1 Remplacement de la table seeds
                db.execSQL("DROP TABLE IF EXISTS seeds")
                db.execSQL("ALTER TABLE seeds_temp RENAME TO seeds")

                // 3.2 Remplacement de la table perennials
                db.execSQL("DROP TABLE IF EXISTS perennials")
                db.execSQL("ALTER TABLE perennials_temp RENAME TO perennials")

                // 3.3 Validation de la transaction
                db.setTransactionSuccessful()

            } finally {
                db.endTransaction()
            }
        }
    }

    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS notes (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    title TEXT NOT NULL,
                    content TEXT NOT NULL,
                    date INTEGER NOT NULL,
                    photo_path TEXT DEFAULT NULL
                )
            """)
        }
    }

    val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // 1. Migration des activités
            db.execSQL("""
            CREATE TABLE IF NOT EXISTS activities_new (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                type TEXT NOT NULL DEFAULT 'OTHER',
                date INTEGER NOT NULL DEFAULT 0,
                description TEXT NOT NULL DEFAULT '',
                category TEXT DEFAULT NULL,
                quantity REAL DEFAULT NULL
            )
        """)

            db.execSQL("""
            INSERT INTO activities_new
            SELECT
                id,
                CASE
                    WHEN type = 'Semis' OR type = 'Seeding' THEN 'SOWING'
                    WHEN type = 'Plantation' OR type = 'Planting' THEN 'PLANTING'
                    WHEN type = 'Arrosage' OR type = 'Watering' THEN 'WATERING'
                    WHEN type = 'Récolte' OR type = 'Harvest' THEN 'HARVEST'
                    WHEN type = 'Amendement' OR type = 'Amendment' THEN 'AMENDMENT'
                    WHEN type = 'Traitement' OR type = 'Treatment' THEN 'TREATMENT'
                    WHEN type = 'Taille' OR type = 'Pruning' THEN 'PRUNING'
                    WHEN type = 'Bouture' OR type = 'Cutting' THEN 'CUTTING'
                    WHEN type = 'Greffe' OR type = 'Grafting' THEN 'GRAFTING'
                    ELSE 'OTHER'
                END as type,
                date,
                description,
                CASE
                    WHEN category = 'Légume' OR category = 'Vegetable' THEN 'VEGETABLE'
                    WHEN category = 'Fruit' THEN 'FRUIT'
                    WHEN category = 'Aromatique' OR category = 'Herb' THEN 'HERB'
                    ELSE NULL
                END as category,
                quantity
            FROM activities
        """)

            db.execSQL("DROP TABLE activities")
            db.execSQL("ALTER TABLE activities_new RENAME TO activities")

            // 2. Migration des semences
            db.execSQL("""
            CREATE TABLE IF NOT EXISTS seeds_new (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL DEFAULT 'undefined',
                variety TEXT DEFAULT NULL,
                category_key TEXT NOT NULL DEFAULT 'VEGETABLE',
                periods TEXT NOT NULL DEFAULT '[]',
                sync_to_calendar INTEGER NOT NULL DEFAULT 0,
                photo_path TEXT DEFAULT NULL,
                notes TEXT DEFAULT NULL
            )
        """)

            db.execSQL("""
            INSERT INTO seeds_new (
                id, name, variety, category_key, periods,
                sync_to_calendar, photo_path, notes
            )
            SELECT
                id,
                COALESCE(name, 'undefined') as name,
                variety,
                CASE category
                    WHEN 'Légume' THEN 'VEGETABLE'
                    WHEN 'Fleur' THEN 'FLOWER'
                    WHEN 'Aromatique' THEN 'HERB'
                    WHEN 'Engrais vert' THEN 'GREEN_MANURE'
                    ELSE 'OTHER'
                END as category_key,
                COALESCE(periods, '[]') as periods,
                COALESCE(sync_to_calendar, 0) as sync_to_calendar,
                photo_path,
                notes
            FROM seeds
        """)

            db.execSQL("DROP TABLE seeds")
            db.execSQL("ALTER TABLE seeds_new RENAME TO seeds")

            // 3. Migration des vivaces
            db.execSQL("""
            CREATE TABLE perennials_new (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL DEFAULT 'undefined',
                variety TEXT DEFAULT NULL,
                type_key TEXT NOT NULL DEFAULT 'OTHER',
                periods TEXT NOT NULL DEFAULT '[]',
                multiplication_method TEXT DEFAULT NULL,
                sync_to_calendar INTEGER NOT NULL DEFAULT 0,
                photo_path TEXT DEFAULT NULL,
                notes TEXT DEFAULT NULL
            )
        """)

            db.execSQL("""
            INSERT INTO perennials_new (
                id, name, variety, type_key, periods,
                multiplication_method, sync_to_calendar, photo_path, notes
            )
            SELECT
                id,
                COALESCE(name, 'undefined') as name,
                variety,
                CASE type
                    WHEN 'Couvre-sol' OR type = 'Ground cover' THEN 'GROUND_COVER'
                    WHEN 'Arbuste' OR type = 'Bush' THEN 'BUSH'
                    WHEN 'Arbrisseau' OR type = 'Shrub' THEN 'SHRUB'
                    WHEN 'Arbre' OR type = 'Tree' THEN 'TREE'
                    WHEN 'Grimpante' OR type = 'Climbing' THEN 'CLIMBING'
                    WHEN 'Champignon' OR type = 'Mushroom' THEN 'MUSHROOM'
                    ELSE 'OTHER'
                END as type_key,
                COALESCE(periods, '[]') as periods,
                multiplication_method,
                COALESCE(sync_to_calendar, 0) as sync_to_calendar,
                photo_path,
                notes
            FROM perennials
        """)

            db.execSQL("DROP TABLE perennials")
            db.execSQL("ALTER TABLE perennials_new RENAME TO perennials")
        }
    }

    val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // 1. Créer la table d'association entre activités et semences
            db.execSQL("""
            CREATE TABLE IF NOT EXISTS activity_seed_associations (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                activity_id INTEGER NOT NULL,
                seed_id INTEGER NOT NULL,
                FOREIGN KEY (activity_id) REFERENCES activities(id) ON DELETE CASCADE,
                FOREIGN KEY (seed_id) REFERENCES seeds(id) ON DELETE CASCADE,
                UNIQUE(activity_id, seed_id)
            )
        """)

            // 2. Créer les index pour la table activity_seed_associations
            db.execSQL("CREATE INDEX IF NOT EXISTS index_activity_seed_associations_activity_id ON activity_seed_associations(activity_id)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_activity_seed_associations_seed_id ON activity_seed_associations(seed_id)")

            // 3. Créer la table d'association entre activités et vivaces
            db.execSQL("""
            CREATE TABLE IF NOT EXISTS activity_perennial_associations (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                activity_id INTEGER NOT NULL,
                perennial_id INTEGER NOT NULL,
                FOREIGN KEY (activity_id) REFERENCES activities(id) ON DELETE CASCADE,
                FOREIGN KEY (perennial_id) REFERENCES perennials(id) ON DELETE CASCADE,
                UNIQUE(activity_id, perennial_id)
            )
        """)

            // 4. Créer les index pour la table activity_perennial_associations
            db.execSQL("CREATE INDEX IF NOT EXISTS index_activity_perennial_associations_activity_id ON activity_perennial_associations(activity_id)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_activity_perennial_associations_perennial_id ON activity_perennial_associations(perennial_id)")
        }
    }

    val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Supprimer les index existants pour éviter les conflits
            try {
                db.execSQL("DROP INDEX IF EXISTS index_activity_seed_associations_activity_id")
                db.execSQL("DROP INDEX IF EXISTS index_activity_seed_associations_seed_id")
                db.execSQL("DROP INDEX IF EXISTS index_activity_seed_associations_activity_id_seed_id")
            } catch (e: Exception) {
                // Ignorer les erreurs si les index n'existent pas
            }

            // Supprimer complètement les tables
            db.execSQL("DROP TABLE IF EXISTS activity_seed_associations")
            db.execSQL("DROP TABLE IF EXISTS activity_perennial_associations")

            // Recréer les tables avec exactement la structure attendue
            db.execSQL("""
            CREATE TABLE IF NOT EXISTS activity_seed_associations (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                activity_id INTEGER NOT NULL,
                seed_id INTEGER NOT NULL,
                FOREIGN KEY (activity_id) REFERENCES activities(id) ON DELETE CASCADE,
                FOREIGN KEY (seed_id) REFERENCES seeds(id) ON DELETE CASCADE
            )
        """)

            db.execSQL("""
            CREATE TABLE IF NOT EXISTS activity_perennial_associations (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                activity_id INTEGER NOT NULL,
                perennial_id INTEGER NOT NULL,
                FOREIGN KEY (activity_id) REFERENCES activities(id) ON DELETE CASCADE,
                FOREIGN KEY (perennial_id) REFERENCES perennials(id) ON DELETE CASCADE
            )
        """)

            // Créer les index exactement comme attendus
            db.execSQL("CREATE INDEX IF NOT EXISTS index_activity_seed_associations_activity_id ON activity_seed_associations(activity_id)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_activity_seed_associations_seed_id ON activity_seed_associations(seed_id)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_activity_seed_associations_activity_id_seed_id ON activity_seed_associations(activity_id, seed_id)")

            db.execSQL("CREATE INDEX IF NOT EXISTS index_activity_perennial_associations_activity_id ON activity_perennial_associations(activity_id)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_activity_perennial_associations_perennial_id ON activity_perennial_associations(perennial_id)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_activity_perennial_associations_activity_id_perennial_id ON activity_perennial_associations(activity_id, perennial_id)")
        }
    }

    val MIGRATION_11_12 = object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Ajouter la colonne plants_count à la table activities
            db.execSQL("ALTER TABLE activities ADD COLUMN plants_count INTEGER DEFAULT NULL")
        }
    }

    val MIGRATION_12_13 = object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Pas besoin de modifier la structure des tables
            // Cette migration sert uniquement à reconnaître le nouveau type BULB
        }
    }

    val MIGRATION_13_14 = object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Créer la table des plans de jardin
            db.execSQL("""
              CREATE TABLE IF NOT EXISTS garden_plans (
                  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                  name TEXT NOT NULL,
                  width_cm INTEGER NOT NULL,
                  height_cm INTEGER NOT NULL,
                  grid_size_cm INTEGER NOT NULL DEFAULT 10,
                  is_default INTEGER NOT NULL DEFAULT 0,
                  created_date INTEGER NOT NULL,
                  last_modified_date INTEGER NOT NULL
              )
          """)

            // Créer la table des parcelles de jardin
            db.execSQL("""
              CREATE TABLE IF NOT EXISTS garden_plots (
                  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                  garden_plan_id INTEGER NOT NULL,
                  name TEXT NOT NULL,
                  shape_key TEXT NOT NULL,
                  x_position REAL NOT NULL,
                  y_position REAL NOT NULL,
                  width_cm INTEGER NOT NULL,
                  height_cm INTEGER NOT NULL,
                  rotation_degrees REAL NOT NULL DEFAULT 0,
                  notes TEXT,
                  color INTEGER,
                  FOREIGN KEY (garden_plan_id) REFERENCES garden_plans(id) ON DELETE CASCADE
              )
          """)

            // Créer l'index pour garden_plots
            db.execSQL("CREATE INDEX IF NOT EXISTS index_garden_plots_garden_plan_id ON garden_plots(garden_plan_id)")

            // Créer la table des placements de plantes
            db.execSQL("""
              CREATE TABLE IF NOT EXISTS plant_placements (
                  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                  garden_plot_id INTEGER NOT NULL,
                  seed_id INTEGER,
                  perennial_id INTEGER,
                  name TEXT NOT NULL,
                  x_position REAL NOT NULL,
                  y_position REAL NOT NULL,
                  width_cm INTEGER NOT NULL,
                  height_cm INTEGER NOT NULL,
                  rotation_degrees REAL NOT NULL DEFAULT 0,
                  planting_date INTEGER,
                  activity_id INTEGER,
                  completed INTEGER NOT NULL DEFAULT 0,
                  completed_date INTEGER,
                  FOREIGN KEY (garden_plot_id) REFERENCES garden_plots(id) ON DELETE CASCADE
              )
          """)

            // Créer l'index pour plant_placements
            db.execSQL("CREATE INDEX IF NOT EXISTS index_plant_placements_garden_plot_id ON plant_placements(garden_plot_id)")
        }
    }

    val MIGRATION_14_15 = object : Migration(14, 15) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Ajouter la colonne garden_plot_id à la table activities
            db.execSQL("ALTER TABLE activities ADD COLUMN garden_plot_id INTEGER DEFAULT NULL")
        }
    }

    val MIGRATION_15_16 = object : Migration(15, 16) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Ajouter les colonnes shape_type et path_texture à la table plant_placements
            db.execSQL("ALTER TABLE plant_placements ADD COLUMN shape_type TEXT NOT NULL DEFAULT 'CIRCLE'")
            db.execSQL("ALTER TABLE plant_placements ADD COLUMN path_texture TEXT DEFAULT NULL")
        }
    }

    val MIGRATION_16_17 = object : Migration(16, 17) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Ajouter la colonne color à la table plant_placements
            db.execSQL("ALTER TABLE plant_placements ADD COLUMN color INTEGER DEFAULT NULL")
        }
    }

    val MIGRATION_17_18 = object : Migration(17, 18) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Ajouter les colonnes pour marquer les activités comme terminées
            db.execSQL("ALTER TABLE activities ADD COLUMN is_completed INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE activities ADD COLUMN completed_date INTEGER DEFAULT NULL")
        }
    }

    val MIGRATION_18_19 = object : Migration(18, 19) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Ajouter la colonne pour la méthode de multiplication
            db.execSQL("ALTER TABLE activities ADD COLUMN multiplication_method TEXT DEFAULT NULL")
        }
    }

    val MIGRATION_19_20 = object : Migration(19, 20) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Migrer les activités CUTTING vers MULTIPLICATION avec method = CUTTING
            db.execSQL("""
                UPDATE activities
                SET type = 'MULTIPLICATION', multiplication_method = 'CUTTING'
                WHERE type = 'CUTTING'
            """)

            // Migrer les activités GRAFTING vers MULTIPLICATION avec method = GRAFTING
            db.execSQL("""
                UPDATE activities
                SET type = 'MULTIPLICATION', multiplication_method = 'GRAFTING'
                WHERE type = 'GRAFTING'
            """)
        }
    }

    val MIGRATION_20_21 = object : Migration(20, 21) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Migrer toutes les graines catégorisées comme 'FRUIT' vers 'VEGETABLE'
            // pour éviter la confusion entre fruits botaniques et légumes culinaires
            db.execSQL("""
                UPDATE seeds
                SET category_key = 'VEGETABLE'
                WHERE category_key = 'FRUIT'
            """)
        }
    }

    val MIGRATION_21_22 = object : Migration(21, 22) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Ajout du suivi des coûts (phase 9.5)
            db.execSQL("ALTER TABLE activities ADD COLUMN cost REAL DEFAULT NULL")
            db.execSQL("ALTER TABLE activities ADD COLUMN purchase_category TEXT DEFAULT NULL")
        }
    }

    val MIGRATION_22_23 = object : Migration(22, 23) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Ajout du prix au kg sur les fiches plantes (phase 9.6)
            db.execSQL("ALTER TABLE seeds ADD COLUMN price_per_kg REAL DEFAULT NULL")
            db.execSQL("ALTER TABLE perennials ADD COLUMN price_per_kg REAL DEFAULT NULL")
        }
    }

    val MIGRATION_23_24 = object : Migration(23, 24) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Ajout de l'ID d'événement calendrier pour la sync (phase 9.8)
            db.execSQL("ALTER TABLE activities ADD COLUMN calendar_event_id INTEGER DEFAULT NULL")
        }
    }

    val MIGRATION_24_25 = object : Migration(24, 25) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Catégorie de récolte portée par la plante (phase 10.11)
            db.execSQL("ALTER TABLE seeds ADD COLUMN harvest_category_key TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE perennials ADD COLUMN harvest_category_key TEXT DEFAULT NULL")

            // 1. D'après l'historique : catégorie la plus fréquente des récoltes associées à la plante
            db.execSQL("""
                UPDATE seeds SET harvest_category_key = (
                    SELECT a.category FROM activities a
                    JOIN activity_seed_associations s ON s.activity_id = a.id
                    WHERE s.seed_id = seeds.id AND a.type = 'HARVEST' AND a.category IS NOT NULL
                    GROUP BY a.category ORDER BY COUNT(*) DESC, MAX(a.date) DESC LIMIT 1
                )
            """.trimIndent())
            db.execSQL("""
                UPDATE perennials SET harvest_category_key = (
                    SELECT a.category FROM activities a
                    JOIN activity_perennial_associations p ON p.activity_id = a.id
                    WHERE p.perennial_id = perennials.id AND a.type = 'HARVEST' AND a.category IS NOT NULL
                    GROUP BY a.category ORDER BY COUNT(*) DESC, MAX(a.date) DESC LIMIT 1
                )
            """.trimIndent())

            // 2. Sinon, d'après la catégorie (annuelles) ou le type (vivaces)
            db.execSQL("""
                UPDATE seeds SET harvest_category_key = CASE category_key
                    WHEN 'VEGETABLE' THEN 'VEGETABLE'
                    WHEN 'HERB' THEN 'HERB'
                    WHEN 'FLOWER' THEN 'FLOWER'
                    ELSE NULL END
                WHERE harvest_category_key IS NULL
            """.trimIndent())
            db.execSQL("""
                UPDATE perennials SET harvest_category_key = 'MUSHROOM'
                WHERE harvest_category_key IS NULL AND type_key = 'MUSHROOM'
            """.trimIndent())
        }
    }

    val MIGRATION_25_26 = object : Migration(25, 26) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Stock et âge des graines (phase 10.1)
            db.execSQL("ALTER TABLE seeds ADD COLUMN seed_year INTEGER DEFAULT NULL")
            db.execSQL("ALTER TABLE seeds ADD COLUMN stock_level_key TEXT DEFAULT NULL")
        }
    }

    val MIGRATION_26_27 = object : Migration(26, 27) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Suivi de la germination des semis (phase 10.2)
            db.execSQL("ALTER TABLE activities ADD COLUMN seeds_sown INTEGER DEFAULT NULL")
            db.execSQL("ALTER TABLE activities ADD COLUMN emergence_date INTEGER DEFAULT NULL")
            db.execSQL("ALTER TABLE activities ADD COLUMN emerged_count INTEGER DEFAULT NULL")
        }
    }

    val MIGRATION_27_28 = object : Migration(27, 28) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Semis échelonnés (phase 10.3)
            db.execSQL("ALTER TABLE activities ADD COLUMN series_id TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE activities ADD COLUMN series_index INTEGER DEFAULT NULL")
            db.execSQL("ALTER TABLE activities ADD COLUMN series_size INTEGER DEFAULT NULL")
        }
    }

    val MIGRATION_28_29 = object : Migration(28, 29) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Grainothèque (phase 10.7)
            db.execSQL("ALTER TABLE seeds ADD COLUMN origin_key TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE seeds ADD COLUMN origin_source TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE seeds ADD COLUMN for_exchange INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_29_30 = object : Migration(29, 30) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Frise photo (phase 10.6) : notes rattachées à des plantes et à une parcelle
            db.execSQL("ALTER TABLE notes ADD COLUMN seed_ids TEXT NOT NULL DEFAULT '[]'")
            db.execSQL("ALTER TABLE notes ADD COLUMN perennial_ids TEXT NOT NULL DEFAULT '[]'")
            db.execSQL("ALTER TABLE notes ADD COLUMN garden_plot_id INTEGER DEFAULT NULL")
        }
    }

    val MIGRATION_30_31 = object : Migration(30, 31) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Journal des maladies et ravageurs (phase 10.5)
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `plant_problems` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`problem_key` TEXT NOT NULL, " +
                    "`custom_name` TEXT DEFAULT NULL, " +
                    "`date` INTEGER NOT NULL, " +
                    "`seed_ids` TEXT NOT NULL DEFAULT '[]', " +
                    "`perennial_ids` TEXT NOT NULL DEFAULT '[]', " +
                    "`garden_plot_id` INTEGER DEFAULT NULL, " +
                    "`treatment` TEXT NOT NULL DEFAULT '', " +
                    "`outcome_key` TEXT NOT NULL DEFAULT 'ONGOING', " +
                    "`notes` TEXT NOT NULL DEFAULT '')"
            )
        }
    }

    val ALL_MIGRATIONS: Array<Migration> = arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
        MIGRATION_7_8,
        MIGRATION_8_9,
        MIGRATION_9_10,
        MIGRATION_10_11,
        MIGRATION_11_12,
        MIGRATION_12_13,
        MIGRATION_13_14,
        MIGRATION_14_15,
        MIGRATION_15_16,
        MIGRATION_16_17,
        MIGRATION_17_18,
        MIGRATION_18_19,
        MIGRATION_19_20,
        MIGRATION_20_21,
        MIGRATION_21_22,
        MIGRATION_22_23,
        MIGRATION_23_24,
        MIGRATION_24_25,
        MIGRATION_25_26,
        MIGRATION_26_27,
        MIGRATION_27_28,
        MIGRATION_28_29,
        MIGRATION_29_30,
        MIGRATION_30_31
    )
}

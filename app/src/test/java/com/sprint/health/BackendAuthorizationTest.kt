package com.sprint.health

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class BackendAuthorizationTest {

    private fun resolveProjectFile(relativePath: String): File {
        val userDir = System.getProperty("user.dir") ?: "."
        val candidates = listOf(
            File(relativePath),
            File("../$relativePath"),
            File(userDir, relativePath),
            File(File(userDir).parentFile, relativePath)
        )
        return candidates.firstOrNull { it.exists() } ?: File(relativePath)
    }

    private val migrationFile get() = resolveProjectFile("supabase/migrations/20261115000000_create_profiles_and_auth.sql")
    private val package2MigrationFile get() = resolveProjectFile("supabase/migrations/20261115010000_add_onboarding_profile_fields.sql")
    private val package3MigrationFile get() = resolveProjectFile("supabase/migrations/20261115020000_create_sync_tables.sql")
    private val testFile get() = resolveProjectFile("supabase/tests/auth_rls_test.sql")
    private val syncTestFile get() = resolveProjectFile("supabase/tests/sync_rls_test.sql")
    private val configFile get() = resolveProjectFile("supabase/config.toml")

    @Test
    fun migrationFile_existsAndEnablesRowLevelSecurity() {
        assertTrue("Migration file must exist", migrationFile.exists())
        val sql = migrationFile.readText().lowercase()

        assertTrue(
            "Must enable row level security on profiles",
            sql.contains("alter table public.profiles enable row level security;")
        )
    }

    @Test
    fun invariant1And2And3_enforcesProfileIsolationPolicies() {
        val sql = migrationFile.readText()

        // 1. SELECT policy restricted to auth.uid() = id
        assertTrue(
            "SELECT policy must check auth.uid() = id",
            sql.contains("create policy \"Users can select their own profile\"") &&
                sql.contains("using (auth.uid() = id);")
        )

        // 2. INSERT policy restricted to auth.uid() = id
        assertTrue(
            "INSERT policy must check auth.uid() = id",
            sql.contains("create policy \"Users can insert their own profile\"") &&
                sql.contains("with check (auth.uid() = id);")
        )

        // 3. UPDATE policy restricted to auth.uid() = id
        assertTrue(
            "UPDATE policy must check auth.uid() = id",
            sql.contains("create policy \"Users can update their own profile\"") &&
                sql.contains("using (auth.uid() = id)") &&
                sql.contains("with check (auth.uid() = id);")
        )

        // 4. DELETE policy restricted to auth.uid() = id
        assertTrue(
            "DELETE policy must check auth.uid() = id",
            sql.contains("create policy \"Users can delete their own profile\"") &&
                sql.contains("for delete")
        )
    }

    @Test
    fun invariant5And6_cascadingDeletionAndForeignKeyIntegrity() {
        val sql = migrationFile.readText().lowercase()

        assertTrue(
            "profiles table id must reference auth.users(id) on delete cascade",
            sql.contains("references auth.users(id) on delete cascade")
        )
    }

    @Test
    fun invariant8_autoProfileCreationTrigger() {
        val sql = migrationFile.readText().lowercase()

        assertTrue(
            "Must define handle_new_user function",
            sql.contains("create or replace function public.handle_new_user()")
        )
        assertTrue(
            "Must attach trigger to auth.users after insert",
            sql.contains("trigger on_auth_user_created") &&
                sql.contains("after insert on auth.users")
        )
        assertTrue(
            "Function must run with security definer",
            sql.contains("security definer")
        )
    }

    @Test
    fun invariant7And9And10_testScriptCoversAllAuthorizationInvariants() {
        assertTrue("Test SQL file must exist", testFile.exists())
        val testSql = testFile.readText()

        assertTrue(testSql.contains("TEST 1: User A can access own profile"))
        assertTrue(testSql.contains("TEST 2: User B can access own profile"))
        assertTrue(testSql.contains("TEST 3: User A cannot read User B's private records"))
        assertTrue(testSql.contains("TEST 4: User A cannot update or delete User B's records"))
        assertTrue(testSql.contains("TEST 5: User A cannot insert records owned by User B"))
        assertTrue(testSql.contains("TEST 6: User A cannot change ownership of their existing record"))
        assertTrue(testSql.contains("TEST 7: Anonymous clients cannot access protected data"))
        assertTrue(testSql.contains("TEST 8: Child records cannot reference unauthorized parents"))
        assertTrue(testSql.contains("TEST 9: Account profile creation is idempotent"))
        assertTrue(testSql.contains("TEST 10: Invalid or expired authentication cannot access protected data"))
    }

    @Test
    fun supabaseConfig_hasAuthDeepLinksConfigured() {
        assertTrue("Supabase config must exist", configFile.exists())
        val config = configFile.readText()

        assertTrue("Must declare sprint://auth redirect URI", config.contains("sprint://auth/**"))
        assertTrue("Must enable signup", config.contains("enable_signup = true"))
    }

    @Test
    fun package2Migration_addsFitnessGoalsAndWeeklyWorkoutTarget() {
        assertTrue("Package 2 migration file must exist", package2MigrationFile.exists())
        val sql = package2MigrationFile.readText().lowercase()

        assertTrue(
            "Must add fitness_goals text array column",
            sql.contains("add column if not exists fitness_goals text[]")
        )
        assertTrue(
            "Must add weekly_workout_target integer column",
            sql.contains("add column if not exists weekly_workout_target integer")
        )
    }

    @Test
    fun package3Migration_createsSyncTablesAndPolicies() {
        assertTrue("Package 3 migration file must exist", package3MigrationFile.exists())
        val sql = package3MigrationFile.readText().lowercase()

        // 1. user_hydration_goals
        assertTrue("Must create user_hydration_goals table", sql.contains("create table if not exists public.user_hydration_goals"))
        assertTrue("Must enable RLS on user_hydration_goals", sql.contains("alter table public.user_hydration_goals enable row level security;"))

        // 2. Additive synchronization columns
        assertTrue("Must add sync columns to step goals", sql.contains("alter table public.user_step_goals") && sql.contains("add column if not exists updated_at"))
        assertTrue("Must add sync columns to hydration entries", sql.contains("alter table public.user_hydration_entries") && sql.contains("add column if not exists updated_at"))
        assertTrue("Must add sync columns to body weight", sql.contains("alter table public.user_body_weight_entries") && sql.contains("add column if not exists updated_at"))
        assertTrue("Must add deleted_at to workout sessions", sql.contains("alter table public.user_workout_sessions") && sql.contains("add column if not exists deleted_at"))

        // 3. Custom workout routines
        assertTrue("Must create user_workout_routines table", sql.contains("create table if not exists public.user_workout_routines"))
        assertTrue("Must create user_routine_exercises child table", sql.contains("create table if not exists public.user_routine_exercises"))
        assertTrue("Must create user_routine_sets child table", sql.contains("create table if not exists public.user_routine_sets"))

        // 4. Deletion RPC
        assertTrue("Must define delete_user_account RPC", sql.contains("create or replace function public.delete_user_account()"))

        // 5. Sync test file
        assertTrue("Sync RLS test script must exist", syncTestFile.exists())
        val testSql = syncTestFile.readText()
        assertTrue(testSql.contains("TEST 1: User A can insert and manage their own hydration goals"))
        assertTrue(testSql.contains("TEST 2: User B cannot read User A's hydration goals"))
        assertTrue(testSql.contains("TEST 3: User A can create custom workout routine"))
        assertTrue(testSql.contains("TEST 4: User B cannot insert child routine exercise into User A routine"))
        assertTrue(testSql.contains("TEST 5: User can soft-delete workout session"))
    }
}

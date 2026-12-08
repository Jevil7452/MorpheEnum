package com.example.morpheenum.data.known

import android.database.sqlite.SQLiteDatabase
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Reads the patch sources Morphe Manager already has, using root (KernelSU / Magisk `su`).
 *
 * Morphe keeps them in a Room database, table `patch_bundles` (`source` TEXT, `removed` INTEGER).
 * The database files are streamed out with `su -c cat` into our own cache dir and opened there,
 * so Morphe's files are never modified and no SELinux relabelling is needed.
 */
class MorpheSourcesReader(private val cacheDir: File) {

    sealed interface Result {
        /** [keys] are [SourceKeys] values; [rawSources] is every non-removed source string. */
        data class Success(val keys: Set<String>, val rawSources: List<String>) : Result
        /** No `su` binary, or this app hasn't been granted root. */
        data object RootUnavailable : Result
        /** Root works but may not read other apps' files (e.g. a KernelSU profile without capabilities). */
        data object PermissionDenied : Result
        /** Root works but no database with a `patch_bundles` table was found. */
        data object NoDatabase : Result
        data class Failed(val detail: String) : Result
    }

    suspend fun read(): Result = withContext(Dispatchers.IO) {
        val workDir = File(cacheDir, "morphe-db").apply { deleteRecursively(); mkdirs() }
        try {
            val listing = su("ls $DB_DIR") ?: return@withContext Result.RootUnavailable
            if (listing.exitCode != 0) {
                // Log who root actually is: KernelSU app profiles can drop capabilities or
                // pick a restricted SELinux domain, which shows up as "Permission denied".
                val whoami = su("id; cat /proc/self/attr/current; grep Cap /proc/self/status; getenforce")
                Log.w(TAG, "Root identity: ${whoami?.stdout?.decodeToString()?.trim()}")
                return@withContext when {
                    whoami?.exitCode != 0 -> Result.RootUnavailable
                    "Permission denied" in listing.stderr -> Result.PermissionDenied
                    else -> Result.NoDatabase
                }
            }
            val names = listing.stdout.decodeToString().lines().map { it.trim() }
                .filter { it.isNotEmpty() && SAFE_NAME.matches(it) }

            val databases = names.filter { name -> SIDE_FILES.none { name.endsWith(it) } }
            Log.d(TAG, "Files in $DB_DIR: $names")
            for (db in databases) {
                for (name in listOf(db, "$db-wal", "$db-shm").filter { it in names }) {
                    val out = su("cat $DB_DIR/$name") ?: return@withContext Result.RootUnavailable
                    if (out.exitCode != 0) return@withContext Result.Failed("cat $name exited ${out.exitCode}")
                    File(workDir, name).writeBytes(out.stdout)
                }
                val sources = querySources(File(workDir, db)) ?: continue
                Log.d(TAG, "Morphe sources from $db: $sources")
                val keys = sources.mapNotNullTo(HashSet()) { SourceKeys.fromMorpheSource(it) }
                return@withContext Result.Success(keys, sources)
            }
            Log.w(TAG, "No database with a patch_bundles table among $databases")
            Result.NoDatabase
        } catch (e: Exception) {
            Log.w(TAG, "Reading Morphe sources failed", e)
            Result.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            workDir.deleteRecursively()
        }
    }

    /** Null if [file] isn't Morphe's database. */
    private fun querySources(file: File): List<String>? {
        // Read-write on our private copy so SQLite can replay the copied WAL file.
        val db = try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
        } catch (e: Exception) {
            return null
        }
        return db.use {
            val hasTable = it.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'patch_bundles'", null
            ).use { c -> c.moveToFirst() }
            if (!hasTable) return null

            val hasRemoved = it.rawQuery("PRAGMA table_info(patch_bundles)", null).use { c ->
                val nameIndex = c.getColumnIndexOrThrow("name")
                generateSequence { if (c.moveToNext()) c.getString(nameIndex) else null }.any { col -> col == "removed" }
            }
            val sql = "SELECT source FROM patch_bundles" + if (hasRemoved) " WHERE removed = 0" else ""
            it.rawQuery(sql, null).use { c ->
                buildList { while (c.moveToNext()) c.getString(0)?.let(::add) }
            }
        }
    }

    private class Output(val exitCode: Int, val stdout: ByteArray, val stderr: String)

    /**
     * Runs [command] as root. Null when `su` is missing or the process can't start.
     *
     * Android isolates app data per mount namespace: from inside this app's namespace,
     * `/data/data` only shows our own folder. `--mount-master` (KernelSU and Magisk) runs the
     * command in the global namespace where Morphe's folder is visible. Plain `su -c` is the
     * fallback for `su` builds that don't know the flag.
     */
    private fun su(command: String): Output? {
        val global = exec(listOf("su", "--mount-master", "-c", command)) ?: return null
        if (global.exitCode == 0) return global
        Log.w(TAG, "su --mount-master -c '$command' exited ${global.exitCode}: ${global.stderr}")
        val plain = exec(listOf("su", "-c", command)) ?: return global
        if (plain.exitCode != 0) Log.w(TAG, "su -c '$command' exited ${plain.exitCode}: ${plain.stderr}")
        return if (plain.exitCode == 0) plain else global
    }

    private fun exec(args: List<String>): Output? {
        val process = try {
            ProcessBuilder(args).start()
        } catch (e: IOException) {
            Log.w(TAG, "Can't start ${args.first()}", e)
            return null
        }
        process.outputStream.close()
        // Drain stderr on its own thread so a full stderr pipe can't block the stdout read.
        var stderr = ""
        val errReader = Thread { stderr = process.errorStream.bufferedReader().use { it.readText() }.trim() }
            .apply { start() }
        val stdout = process.inputStream.use { it.readBytes() }
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroy()
            return Output(-1, stdout, "timed out")
        }
        errReader.join(1_000)
        return Output(process.exitValue(), stdout, stderr)
    }

    private companion object {
        const val TAG = "MorpheSources"
        const val DB_DIR = "/data/data/app.morphe.manager/databases"
        val SIDE_FILES = listOf("-wal", "-shm", "-journal")
        /** Guards the shell command: only plain file names are interpolated. */
        val SAFE_NAME = Regex("[A-Za-z0-9._-]+")
    }
}

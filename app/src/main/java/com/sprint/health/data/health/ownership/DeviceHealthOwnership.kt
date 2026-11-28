package com.sprint.health.data.health.ownership

import android.content.Context
import android.util.AtomicFile
import com.sprint.health.data.local.SprintDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant

/** Stored outside Android backup; contains hashes/authorization metadata, no measurements. */
class FileOwnershipStorage(file:File):OwnershipStorage {
    private val atomic=AtomicFile(file)
    private val failureMarker=File(file.path+".unavailable")
    override fun load():Map<DeviceHealthProvider,ProviderBinding> {
        check(!failureMarker.exists()) { "Ownership persistence previously failed" }
        if(!atomic.baseFile.exists() && !File(atomic.baseFile.path+".bak").exists()) return emptyMap()
        val json=JSONObject(atomic.openRead().bufferedReader().use { it.readText() })
        check(json.getInt("version")==1)
        return DeviceHealthProvider.entries.mapNotNull { p ->
            val b=json.optJSONObject(p.name) ?: return@mapNotNull null
            fun instant(key:String)=if(b.isNull(key)) null else Instant.parse(b.getString(key))
            val intervals=b.getJSONArray("intervals")
            p to ProviderBinding(
                owner=if(b.isNull("owner")) null else b.getString("owner"),generation=b.getLong("generation"),
                authorization=HealthAuthorization.valueOf(b.getString("authorization")),
                intervals=(0 until intervals.length()).map { i -> val v=intervals.getJSONObject(i)
                    HealthInterval(Instant.parse(v.getString("start")),if(v.isNull("end")) null else Instant.parse(v.getString("end"))) },
                floor=instant("floor"),selected=b.getBoolean("selected"),phase=RecordingPhase.valueOf(b.getString("phase")),
                session=b.optJSONObject("session")?.let { v -> OwnedRecording(v.getString("id"),Instant.parse(v.getString("start")),if(v.isNull("end")) null else Instant.parse(v.getString("end"))) },
                reason=if(b.isNull("reason")) null else b.getString("reason"),
                permissions=b.optJSONArray("permissions")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
            )
        }.toMap()
    }
    override fun save(bindings:Map<DeviceHealthProvider,ProviderBinding>) {
        val json=JSONObject().put("version",1)
        bindings.forEach { (p,b) -> json.put(p.name,JSONObject()
            .put("owner",b.owner ?: JSONObject.NULL).put("generation",b.generation).put("authorization",b.authorization.name)
            .put("intervals",JSONArray(b.intervals.map { JSONObject().put("start",it.start.toString()).put("end",it.end?.toString() ?: JSONObject.NULL) }))
            .put("floor",b.floor?.toString() ?: JSONObject.NULL).put("selected",b.selected).put("phase",b.phase.name)
            .put("session",b.session?.let { JSONObject().put("id",it.id).put("start",it.start.toString()).put("end",it.end?.toString() ?: JSONObject.NULL) } ?: JSONObject.NULL)
            .put("reason",b.reason ?: JSONObject.NULL).put("permissions",b.permissions?.let { JSONArray(it.toList()) } ?: JSONObject.NULL)) }
        val stream=atomic.startWrite()
        try { stream.write(json.toString().toByteArray());atomic.finishWrite(stream) }
        catch(e:Exception) { atomic.failWrite(stream);runCatching { failureMarker.createNewFile() };throw e }
    }
}

object DeviceHealthOwnership {
    fun owner(userId:String?)=userId?.let { "account:"+SprintDatabase.hashAccountId(it) } ?: "explicit-guest"
    @Volatile private var registry:HealthOwnershipRegistry?=null
    @Synchronized fun get(context:Context):HealthOwnershipRegistry {
        registry?.let { return it }
        val app=context.applicationContext
        val value=HealthOwnershipRegistry(FileOwnershipStorage(File(app.noBackupFilesDir,"device_health_ownership_v1.json")))
        // An absent registry cannot prove that an application-scoped Play
        // services subscription is stopped, even if old preferences say disabled.
        // Require a disclosed stop boundary before the first real subscription;
        // no provider history is probed or silently discarded during migration.
        runCatching { value.markLegacyRecording() }
        registry=value
        return value
    }
}

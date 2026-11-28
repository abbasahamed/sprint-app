package com.sprint.health.data.health.ownership

import androidx.room.withTransaction
import com.sprint.health.data.health.*
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.dao.LocalStepDayDao
import com.sprint.health.data.local.entity.LocalStepDayEntity
import java.time.Instant

class OwnedRecordingPreferences(private val delegate:StepSourcePreferenceStore,private val access:HealthOwnerAccess):StepSourcePreferenceStore {
    private fun binding()=access.registry.binding(DeviceHealthProvider.PhoneRecording)
    override val enabled get()=binding().let { it.owner==access.owner && it.phase==RecordingPhase.Active && it.selected && it.authorization==HealthAuthorization.ForwardOnly && delegate.enabled }
    override val sessionId get()=binding().takeIf { it.owner==access.owner }?.session?.id
    override val startedAt get()=binding().takeIf { it.owner==access.owner }?.session?.start
    override val mode get()=delegate.mode
    override fun activate(id:String,start:Instant):Boolean {
        access.requireActive();val b=binding();check(b.owner==access.owner && b.phase==RecordingPhase.Active)
        val s=checkNotNull(b.session)
        access.select(DeviceHealthProvider.PhoneRecording)
        return delegate.activate(s.id,s.start)
    }
    override fun deactivate():Boolean { access.requireActive();val saved=delegate.deactivate();if(saved) access.select(DeviceHealthProvider.HealthConnect);return saved }
    override fun select(mode:StepSourceMode):Boolean {
        access.requireActive()
        access.select(if(mode==StepSourceMode.Phone) DeviceHealthProvider.PhoneRecording else DeviceHealthProvider.HealthConnect)
        return delegate.select(mode)
    }
}

/** Cached rows remain in their original database. New provider writes need a current permit. */
class OwnedLocalStepDao(private val db:SprintDatabase,private val access:HealthOwnerAccess,private val permission:()->Boolean):LocalStepDayDao {
    private val delegate=db.localStepDayDao()
    private suspend fun <T> read(block:suspend()->T):T { access.requireActive();return block().also { access.requireActive() } }
    override suspend fun daysForDates(dates:List<String>)=read { delegate.daysForDates(dates) }
    override suspend fun days(sessionId:String,dates:List<String>)=read { delegate.days(sessionId,dates) }
    override suspend fun day(sessionId:String,date:String,zone:String)=read { delegate.day(sessionId,date,zone) }
    override suspend fun replace(day:LocalStepDayEntity)=write(day) { delegate.replace(day) }
    override suspend fun reconcile(candidate:LocalStepDayEntity)=write(candidate) { delegate.reconcile(candidate) }
    private suspend fun write(day:LocalStepDayEntity,block:suspend()->Unit) {
        access.requireActive();check(permission())
        val window=StepWindow(Instant.ofEpochMilli(day.windowStart),Instant.ofEpochMilli(day.windowEnd))
        val permit=access.permit(DeviceHealthProvider.PhoneRecording,window,day.sessionId)
        check(permit.windows==listOf(window))
        db.withTransaction { access.validate(permit);check(permission());block();access.validate(permit);check(permission()) }
    }
}

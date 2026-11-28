package com.sprint.health

import com.sprint.health.feature.today.TodayDataProviderImpl

class DemoActivity : MainActivity() {
    override fun demoProvider() = TodayDataProviderImpl()
}

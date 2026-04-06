package com.example.minddump.di

import com.example.minddump.trigger.data.TriggerRouterImpl
import com.example.minddump.trigger.domain.TriggerRouter

object RepositoryModule {
    fun provideTriggerRouter(): TriggerRouter = TriggerRouterImpl()
}

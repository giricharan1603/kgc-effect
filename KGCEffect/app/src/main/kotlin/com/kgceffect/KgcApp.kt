package com.kgceffect

import android.app.Application

/**
 * No analytics, no crash-reporting SDK, no network. Intentionally empty:
 * everything stateful lives in the launcher ViewModel and on-device storage.
 */
class KgcApp : Application()

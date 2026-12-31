package com.project.vortex.callsagent.data.sync

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex

/**
 * One lock for every write that replaces or patches the local mirror of the
 * assigned clients and their appointments. The assigned pull holds it across
 * "fetch + apply"; an appointment action holds it across "request + store".
 * Without it, a pull whose snapshot predates an action could be applied
 * after the action and roll it back (the appointment would vanish and the
 * client would show as Interesado again).
 */
@Singleton
class AssignedMirrorLock @Inject constructor() {
    val mutex: Mutex = Mutex()
}

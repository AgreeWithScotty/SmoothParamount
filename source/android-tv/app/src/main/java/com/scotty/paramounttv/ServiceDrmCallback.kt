package com.scotty.paramounttv

import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.drm.ExoMediaDrm
import androidx.media3.exoplayer.drm.HttpMediaDrmCallback
import androidx.media3.exoplayer.drm.MediaDrmCallback
import com.scotty.paramounttv.catalog.Plan
import java.util.UUID

/** Device provisioning and content licenses have different origins and credentials. */
@UnstableApi
internal class ServiceDrmCallback(plan: Plan) : MediaDrmCallback {
    private val license = HttpMediaDrmCallback(plan.license, true,
        DataSource.Factory { SecureMediaDataSource(plan.license, plan.token, true) })

    override fun executeKeyRequest(uuid: UUID, request: ExoMediaDrm.KeyRequest): MediaDrmCallback.Response =
        license.executeKeyRequest(uuid, request)

    override fun executeProvisionRequest(uuid: UUID, request: ExoMediaDrm.ProvisionRequest): MediaDrmCallback.Response {
        // Use the URL from the device CDM, never the Paramount license endpoint.
        // An empty token ensures no account or content credential goes to it.
        val provision = HttpMediaDrmCallback("", DataSource.Factory {
            SecureMediaDataSource(request.defaultUrl, "", true)
        })
        return provision.executeProvisionRequest(uuid, request)
    }
}

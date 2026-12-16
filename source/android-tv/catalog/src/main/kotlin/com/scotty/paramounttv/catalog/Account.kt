package com.scotty.paramounttv.catalog

import org.json.JSONArray
import org.json.JSONObject

/** Published first-party account operations; credentials stay in the caller's transient form. */
fun ParamountClient.connectCloud(email: String, password: String) {
    val previousAccount = account
    val previousCookies = exportCookies()
    try {
        val fields = JSONObject().put("email", email.trim()).put("password", password)
        val result = try {
            graph("mutation IdentityLogin(\$input:IdentityLoginInput!){identityLogin(input:\$input){success errorCode}}", JSONObject().put("input", fields), "account_connect", anonymous = true, signup = true).optJSONObject("identityLogin")
        } catch (error: ApiException) {
            if (error.code != "OPERATION_UNAVAILABLE") throw error
            graph("mutation SignIn(\$formFields:SignInFormFields!){signIn(formFields:\$formFields){success}}", JSONObject().put("formFields", fields), "account_connect", anonymous = true, signup = true).optJSONObject("signIn")
        }
        if (result?.optBoolean("success") != true) throw ApiException("account_connect", "ACCOUNT_SIGN_IN_REJECTED", 0)
        verify()
    } catch (error: Exception) {
        importCookies(previousCookies); account = previousAccount
        throw error
    }
}

fun ParamountClient.registerAccount(fields: Map<String, String>) {
    val form = JSONObject()
    listOf("fullName", "email", "password", "zip", "birthday").forEach { form.put(it, if (it == "password") fields[it].orEmpty() else fields[it].orEmpty().trim()) }
    if (fields["requiredAgreement"] != "Yes") throw ApiException("account_create", "AGREEMENT_REQUIRED", 0)
    form.put("requiredAgreement", true).put("optIn", false)
    val response = try {
        graph("mutation IdentityRegister(\$formFields:SignUpFormFields!){identityRegister(formFields:\$formFields){success errorCode fieldErrors{field message}}}", JSONObject().put("formFields", form), "account_create", anonymous = true, signup = true).optJSONObject("identityRegister")
    } catch (error: ApiException) {
        if (error.code != "OPERATION_UNAVAILABLE") throw error
        graph("mutation SignUp(\$formFields:SignUpFormFields!){signUp(formFields:\$formFields){success}}", JSONObject().put("formFields", form), "account_create", anonymous = true, signup = true).optJSONObject("signUp")
    }
    if (response?.optBoolean("success") != true) {
        val errors = response?.optJSONArray("fieldErrors") ?: JSONArray()
        val message = (0 until errors.length()).mapNotNull { errors.optJSONObject(it)?.optString("message")?.takeIf(String::isNotBlank) }.joinToString(" ").take(300)
        throw ApiException("account_create", "ACCOUNT_CREATION_REJECTED", 0, message)
    }
    verify()
}

fun ParamountClient.sendPasswordRecovery(email: String) {
    if (!email.contains('@')) throw ApiException("account_recovery", "EMAIL_REQUIRED", 0)
    val response = graph("mutation SendForgotPasswordLink(\$email:String!){sendForgotPasswordLink(email:\$email){success}}", JSONObject().put("email", email.trim()), "account_recovery", anonymous = true)
    if (response.optJSONObject("sendForgotPasswordLink")?.optBoolean("success") != true) throw ApiException("account_recovery", "RECOVERY_REQUEST_REJECTED", 0)
}

fun ParamountClient.validateParentPin(pin: String) {
    if (!pin.matches(Regex("[0-9]{4}"))) throw ApiException("profile_pin", "PARENT_PIN_REQUIRED", 0)
    val accepted = graph("query isValidParentalControlPIN(\$pin:String!){isValidParentalControlPIN(pin:\$pin)}", JSONObject().put("pin", pin), "profile_pin").optBoolean("isValidParentalControlPIN")
    if (!accepted) throw ApiException("profile_pin", "PIN_NOT_ACCEPTED", 0)
}

fun ParamountClient.manageProfile(id: String, name: String, type: String, pin: String = "", avatar: String = "") {
    if (name.isBlank()) throw ApiException("profile_save", "PROFILE_NAME_REQUIRED", 0)
    val fromKids = account?.optJSONObject("activeProfile")?.optString("profileType")?.contains("KID", true) == true
    if (fromKids || account?.optBoolean("requirePinSwitchProfileEnabled") == true) {
        if (!pin.matches(Regex("[0-9]{4}"))) throw ApiException("profile_save", "PARENT_PIN_REQUIRED", 0)
        if (!graph("query isValidParentalControlPIN(\$pin:String!){isValidParentalControlPIN(pin:\$pin)}", JSONObject().put("pin", pin), "profile_pin").optBoolean("isValidParentalControlPIN")) throw ApiException("profile_save", "PIN_NOT_ACCEPTED", 0)
    }
    val form = JSONObject().put("name", name.trim()).put("profileType", type.takeIf { it in setOf("ADULT", "KIDS", "YOUNGER_KIDS") } ?: "ADULT")
    if (avatar.isNotBlank()) form.put("profilePic", avatar)
    val response = if (id.isBlank()) {
        graph("mutation createProfile(\$profile:ProfileInput!){createProfile(profile:\$profile){id}}", JSONObject().put("profile", form), "profile_create").optJSONObject("createProfile")
            ?.takeIf { it.optString("id").isNotBlank() }
    } else {
        graph("mutation updateProfile(\$id:String!,\$profile:ProfileInput!){updateProfile(id:\$id,profile:\$profile){success}}", JSONObject().put("id", safeToken(id)).put("profile", form), "profile_save").optJSONObject("updateProfile")?.takeIf { it.optBoolean("success") }
    }
    if (response == null) throw ApiException("profile_save", "PROFILE_SAVE_REJECTED", 0)
    verify()
}

fun ParamountClient.removeProfile(id: String, pin: String = "") {
    if (account?.optJSONObject("activeProfile")?.optString("profileType")?.contains("KID", true) == true || account?.optBoolean("requirePinSwitchProfileEnabled") == true) {
        if (!pin.matches(Regex("[0-9]{4}"))) throw ApiException("profile_delete", "PARENT_PIN_REQUIRED", 0)
        if (!graph("query isValidParentalControlPIN(\$pin:String!){isValidParentalControlPIN(pin:\$pin)}", JSONObject().put("pin", pin), "profile_pin").optBoolean("isValidParentalControlPIN")) throw ApiException("profile_delete", "PIN_NOT_ACCEPTED", 0)
    }
    val profile = account?.optJSONArray("accountProfiles")?.let { rows -> (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }.firstOrNull { it.optString("id") == id } }
        ?: throw ApiException("profile_delete", "PROFILE_NOT_FOUND", 0)
    if (profile.optBoolean("isMasterProfile") || account?.optJSONObject("activeProfile")?.optString("id") == id) throw ApiException("profile_delete", "CANNOT_DELETE_CURRENT_OR_PRIMARY_PROFILE", 0)
    val response = graph("mutation deleteProfile(\$deleteProfileId:String!){deleteProfile(id:\$deleteProfileId){success}}", JSONObject().put("deleteProfileId", safeToken(id)), "profile_delete")
    if (response.optJSONObject("deleteProfile")?.optBoolean("success") != true) throw ApiException("profile_delete", "PROFILE_DELETE_REJECTED", 0)
    verify()
}

fun ParamountClient.profileAvatars(type: String): List<Entry> {
    val response = graph("query avatarGroups(\$profileType:ProfileType!){avatarGroups(profileType:\$profileType){avatars{uuid filepath title avatarSmall}}}", JSONObject().put("profileType", type), "profile_avatars")
    val groups = response.optJSONArray("avatarGroups") ?: JSONArray()
    return (0 until groups.length()).flatMap { group ->
        val rows = groups.optJSONObject(group)?.optJSONArray("avatars") ?: JSONArray()
        (0 until rows.length()).mapNotNull { index -> rows.optJSONObject(index)?.let { avatar ->
            val id = avatar.optString("uuid")
            if (id.isBlank()) null else Entry(avatar.optString("title", "Avatar"), image = avatar.optString("avatarSmall").ifBlank { avatar.optString("filepath") }, action = "avatar", ref = id)
        } }
    }
}

fun ParamountClient.subscriptionRows(): List<Entry> {
    val result = graph("query GetUserSubscription{userSubscription{subscription{planName currency unitAmountInCents activatedAt canceledAt expiresAt currentPeriodEndsAt}}}", JSONObject(), "account_subscription")
    val sub = result.optJSONObject("userSubscription")?.optJSONObject("subscription")
    val rows = ArrayList<Entry>()
    if (sub != null) {
        rows += Entry(sub.optString("planName").ifBlank { "Your Paramount+ plan" }, action = "none")
        for ((key, label) in listOf("currentPeriodEndsAt" to "Current period ends", "expiresAt" to "Access ends", "canceledAt" to "Canceled")) {
            sub.optString(key).takeIf { it.isNotBlank() && it != "null" }?.let { rows += Entry(label, it, action = "none") }
        }
    } else rows += Entry("Subscription details", "Plans billed by another provider are managed with that provider.", action = "none")
    rows += Entry("Manage subscription", "Plan changes, billing details and cancellation", action = "billing-help")
    return rows
}

fun ParamountClient.deviceRows(): List<Entry> {
    val response = graph("query SignedInDevices{signedInDevices{loginDeviceInfoList{deviceDescription isCurrentDevice lastLogin name}}}", JSONObject(), "account_devices")
    val devices = response.optJSONObject("signedInDevices")?.optJSONArray("loginDeviceInfoList") ?: throw ApiException("account_devices", "DEVICES_NOT_RETURNED", 0)
    return (0 until devices.length()).mapNotNull { i -> devices.optJSONObject(i)?.let { device ->
        Entry(device.optString("deviceDescription").ifBlank { device.optString("name", "Device") }, listOf(if (device.optBoolean("isCurrentDevice")) "Current device" else "", device.optString("lastLogin")).filter { it.isNotBlank() }.joinToString(" · "), action = "none")
    } } + Entry("Sign out other devices", "Send the account-security email to manage active devices", action = "devices-email")
}

fun ParamountClient.sendDeviceManagementEmail() {
    val result = graph("mutation signOutAllDevicesSendEmail{signOutAllDevicesSendEmail{success}}", JSONObject(), "account_devices_email")
    if (result.optJSONObject("signOutAllDevicesSendEmail")?.optBoolean("success") != true) throw ApiException("account_devices_email", "DEVICE_EMAIL_REJECTED", 0)
}

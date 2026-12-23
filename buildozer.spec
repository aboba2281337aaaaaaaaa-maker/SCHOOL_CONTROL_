[app]
title = SCHOOL CONTROL
package.name = schoolcontrol
package.domain = com.carter
source.dir = .
source.include_exts = py,png,jpg,kv,atlas,json,xml
version = 0.1.0
requirements = python3,kivy,pyjnius
orientation = portrait
fullscreen = 0

android.permissions = RECEIVE_BOOT_COMPLETED
android.api = 35
android.minapi = 24
android.accept_sdk_license = True
android.archs = arm64-v8a
android.add_src = android_src
android.add_resources = android_res
android.extra_manifest_application_arguments = android_extra_manifest.xml
android.debug_artifact = apk

[buildozer]
log_level = 2
warn_on_root = 1

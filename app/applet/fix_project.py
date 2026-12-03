import os

# 1. Fix VideoSplitterEngine.kt
engine_path = "app/src/main/java/com/videosplitter/pro/splitter/VideoSplitterEngine.kt"
if os.path.exists(engine_path):
    with open(engine_path, "r") as f:
        content = f.read()
    content = content.replace("muxer.stop()", "muxer?.stop()")
    content = content.replace("muxer.release()", "muxer?.release()")
    with open(engine_path, "w") as f:
        f.write(content)
    print("Fixed VideoSplitterEngine.kt")

# 2. Fix NamingSettingsSection.kt
naming_path = "app/src/main/java/com/videosplitter/pro/ui/NamingSettingsSection.kt"
if os.path.exists(naming_path):
    with open(naming_path, "r") as f:
        naming_content = f.read()
    target = 'Text("Include word "Part"", modifier = Modifier.weight(1f))'
    replacement = 'Text("Include word \\\'Part\\\'", modifier = Modifier.weight(1f))'
    if target in naming_content:
        naming_content = naming_content.replace(target, replacement)
    else:
        # fallback replace substring
        naming_content = naming_content.replace('"Include word "Part""', '"Include word \'Part\'"')
    with open(naming_path, "w") as f:
        f.write(naming_content)
    print("Fixed NamingSettingsSection.kt")

# 3. Update applicationId in app/build.gradle.kts
gradle_path = "app/build.gradle.kts"
if os.path.exists(gradle_path):
    with open(gradle_path, "r") as f:
        gradle_content = f.read()
    gradle_content = gradle_content.replace('applicationId = "com.videosplitter.pro"', 'applicationId = "com.aistudio.videosplitter.vspxyz"')
    with open(gradle_path, "w") as f:
        f.write(gradle_content)
    print("Updated applicationId in app/build.gradle.kts")

print("All fixes applied successfully!")

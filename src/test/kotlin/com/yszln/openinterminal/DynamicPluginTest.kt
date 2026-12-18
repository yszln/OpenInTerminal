package com.yszln.openinterminal

import com.intellij.ide.plugins.DynamicPlugins
import com.intellij.ide.plugins.PluginManagerCore
import com.intellij.ide.plugins.IdeaPluginDescriptorImpl
import com.intellij.openapi.extensions.PluginId
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class DynamicPluginTest : BasePlatformTestCase() {
    fun testPluginSupportsInstallationAndUnloadingWithoutRestart() {
        val descriptor = requireNotNull(PluginManagerCore.getPlugin(
            PluginId.getId("com.yszln.OpenInTerminal.OpenInTerminal"),
        )) as IdeaPluginDescriptorImpl
        assertEquals("1.0.1", descriptor.version)
        assertTrue("Plugin requires an IDE restart", DynamicPlugins.allowLoadUnloadWithoutRestart(descriptor))
    }
}

package io.github.qq3.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 语音 deep link 的解析白名单。
 *
 * 这里最重要的断言是「只开放空调」：任何新增高风险动作都必须先确认
 * 它不会绕过 App 内的二次确认与控制密码流程。
 */
class VoiceCommandTest {

    @Test
    fun parsesAirOnAndOff() {
        assertEquals(
            ControlAction.AIR_ON,
            VoiceCommand.parse("qq3://control/air_on"),
        )
        assertEquals(
            ControlAction.AIR_OFF,
            VoiceCommand.parse("qq3://control/air_off"),
        )
    }

    @Test
    fun ignoresQueryFragmentAndTrailingSlash() {
        assertEquals(
            ControlAction.AIR_ON,
            VoiceCommand.parse("qq3://control/air_on/?from=xiaomi#voice"),
        )
        assertEquals(
            ControlAction.AIR_OFF,
            VoiceCommand.parse("  QQ3://CONTROL/AIR_OFF  "),
        )
    }

    @Test
    fun rejectsActionsOutsideWhitelist() {
        val risky = listOf(
            ControlAction.LOCK,
            ControlAction.UNLOCK,
            ControlAction.WINDOW_CLOSE,
            ControlAction.WINDOW_VENT,
            ControlAction.WINDOW_OPEN,
            ControlAction.TRUNK_OPEN,
            ControlAction.TRUNK_CLOSE,
            ControlAction.FRUNK_OPEN,
            ControlAction.FRUNK_CLOSE,
            ControlAction.FIND_CAR,
        )
        for (action in risky) {
            assertNull(
                VoiceCommand.parse("qq3://control/${action.wire}"),
                "${action.label} 不应通过语音 deep link 触发",
            )
        }
    }

    @Test
    fun rejectsMalformedOrForeignLinks() {
        assertNull(VoiceCommand.parse(null))
        assertNull(VoiceCommand.parse(""))
        assertNull(VoiceCommand.parse("   "))
        assertNull(VoiceCommand.parse("qq3://control"))
        assertNull(VoiceCommand.parse("qq3://control/"))
        assertNull(VoiceCommand.parse("qq3://other/air_on"))
        assertNull(VoiceCommand.parse("other://control/air_on"))
        assertNull(VoiceCommand.parse("https://control/air_on"))
        assertNull(VoiceCommand.parse("qq3://control/air_on_extra"))
    }
}

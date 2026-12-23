package io.github.qq3.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 起终点地名选择回归测试。
 *
 * 真机实测（2026-12-23，沧州）：
 * - 起点在家「狮城新悦府」：天地图逆地理返回 65m 外的「沧州经济开发区群众工作中心」，
 *   周边搜索在 140m 处找到「狮城新悦府」（小区）。
 * - 终点在「红星美凯龙」：逆地理返回 77m 外的「黄骅市公安局…驻警点」，
 *   周边搜索在 110m 处找到「红星美凯龙(黄骅金宝商场)」（家具）。
 *
 * 回归锁：有意义的地点类 POI 必须优先于更近的普通 POI，否则起终点又会变成附近机构。
 */
class AddressResolverTest {

    @Test
    fun prefersResidentialCompoundOverNearerGovernmentPoi() {
        val reverse = ReversePlace(
            poi = "沧州经济开发区群众工作中心",
            poiDistance = 65.0,
            road = "海河东路",
            roadDistance = 61.0,
            formattedAddress = "河北省沧州市新华区沧州开发区沧州经济开发区群众工作中心西南约65米",
        )
        val nearby = listOf(
            PlaceCandidate("狮城新悦府", "小区", 140.0),
            PlaceCandidate("河北金锁贸易有限公司", "公司", 187.0),
            PlaceCandidate("沧州第十八中学", "中学", 281.0),
        )

        assertEquals("狮城新悦府", pickPlaceName(reverse, nearby))
    }

    @Test
    fun prefersMallOverNearerPolicePoi() {
        val reverse = ReversePlace(
            poi = "黄骅市公安局巡警特警大队二中队财培驻警点",
            poiDistance = 77.0,
            road = "青年大街",
            roadDistance = 129.0,
            formattedAddress = "河北省沧州市黄骅市黄骅镇黄骅市公安局巡警特警大队二中队财培驻警点西北约77米",
        )
        val nearby = listOf(
            PlaceCandidate("红星美凯龙(黄骅金宝商场)", "家具", 110.0),
            PlaceCandidate("新世纪家园", "小区", 260.0),
            PlaceCandidate("恒傲超市", "超市", 458.0),
        )

        assertEquals("红星美凯龙(黄骅金宝商场)", pickPlaceName(reverse, nearby))
    }

    @Test
    fun ignoresNonMeaningfulNearbyTypes() {
        val reverse = ReversePlace(
            poi = "沧州经济开发区群众工作中心",
            poiDistance = 65.0,
            road = "海河东路",
            roadDistance = 61.0,
            formattedAddress = "河北省沧州市新华区沧州开发区",
        )
        val nearby = listOf(
            PlaceCandidate("金岛社区日间照料服务站", "敬老院", 76.0),
            PlaceCandidate("加油站", "加油站", 89.0),
            PlaceCandidate("华西家园19号楼", "住宅楼", 98.0),
            PlaceCandidate("聚友火锅城", "中餐馆", 256.0),
            PlaceCandidate("沧州经济开发区群众工作中心", "区县级政府机关", 65.0),
        )

        // 这些类型都不在白名单里，退回逆地理的最近 POI
        assertEquals("沧州经济开发区群众工作中心", pickPlaceName(reverse, nearby))
    }

    @Test
    fun ignoresMeaningfulCandidateOutsideRadius() {
        val reverse = ReversePlace(
            poi = "某中心",
            poiDistance = 40.0,
            road = "某路",
            roadDistance = 30.0,
            formattedAddress = "河北省某市",
        )
        val nearby = listOf(
            PlaceCandidate("狮城新悦府", "小区", 501.0),
        )

        assertEquals("某中心", pickPlaceName(reverse, nearby))
    }

    @Test
    fun fallsBackToNearestPoiWhenNoNearbyCandidate() {
        val reverse = ReversePlace(
            poi = "某中心",
            poiDistance = 40.0,
            road = "某路",
            roadDistance = 30.0,
            formattedAddress = "河北省某市",
        )

        assertEquals("某中心", pickPlaceName(reverse, emptyList()))
    }

    @Test
    fun fallsBackToRoadWhenPoiTooFar() {
        val reverse = ReversePlace(
            poi = "某中心",
            poiDistance = 600.0,
            road = "某路",
            roadDistance = 200.0,
            formattedAddress = "河北省某市",
        )

        assertEquals("某路", pickPlaceName(reverse, emptyList()))
    }

    @Test
    fun fallsBackToFormattedAddress() {
        val reverse = ReversePlace(
            poi = null,
            poiDistance = null,
            road = null,
            roadDistance = null,
            formattedAddress = "河北省某市某区",
        )

        assertEquals("河北省某市某区", pickPlaceName(reverse, emptyList()))
    }

    @Test
    fun returnsNullWhenEverythingMissing() {
        val reverse = ReversePlace(
            poi = null,
            poiDistance = null,
            road = null,
            roadDistance = null,
            formattedAddress = null,
        )

        assertNull(pickPlaceName(reverse, emptyList()))
    }

    @Test
    fun meaningfulTypeWhitelist() {
        assertTrue(isMeaningfulPlace("小区", "狮城新悦府"))
        assertTrue(isMeaningfulPlace("家具", "红星美凯龙(黄骅金宝商场)"))
        assertTrue(isMeaningfulPlace("幼儿园/托儿所", "葆贝心幼儿园"))
        assertTrue(isMeaningfulPlace("客运汽车站", "黄骅客运站"))
        // 少数结果没有 typeName，按名称识别公交站
        assertTrue(isMeaningfulPlace("", "369路临时站-公交站"))

        assertFalse(isMeaningfulPlace("敬老院", "金岛社区日间照料服务站"))
        assertFalse(isMeaningfulPlace("加油站", "加油站"))
        assertFalse(isMeaningfulPlace("住宅楼", "华西家园19号楼"))
        assertFalse(isMeaningfulPlace("中餐馆", "聚友火锅城"))
        assertFalse(isMeaningfulPlace("区县级政府机关", "沧州经济开发区群众工作中心"))
        assertFalse(isMeaningfulPlace("派出所", "黄骅市公安局驻冠兴商城警务室"))
    }
}

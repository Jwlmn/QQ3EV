package io.github.qq3.shared.api

/** QQ3 允许读取的 NTSP 路径白名单。 */
internal object Routes {
    val read = setOf(
        "/asd/v1/baseData/vehicle/permissions",
        "/asd/v1/rt/data",
        "/asd/v1/vehicle/charge",
        "/asd/v1/vehicle/drive/record",
        "/asd/v1/vehicle/drive/record/day",
        "/asd/v1/vehicle/drive/record/last",
        "/asd/v1/vehicle/drive/record/last/detail",
        "/asd/v1/vehicle/drive/record/state",
    )
}

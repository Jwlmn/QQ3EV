package io.github.qq3.shared

/**
 * 车辆基础信息。
 *
 * 放在 commonMain 是因为它是纯数据，且 UI 层（commonMain）需要引用。
 */
data class Vehicle(
    val vin: String,
    val name: String?,
    val model: String?,
    val isDefault: Boolean,
    val imageUrl: String?,
) {
    /** 仅显示后 4 位，避免完整 VIN 出现在 UI / 日志 / 截图 */
    val maskedVin: String get() = "****${vin.takeLast(4)}"
}

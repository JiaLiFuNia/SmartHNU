package com.smart.htu.api.module

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.annotations.JsonAdapter
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import kotlinx.serialization.Serializable
import java.lang.reflect.Type
import java.time.LocalDate
import java.time.LocalTime

data class TodayCoursePost(
    val todaykb: String = "1"
)

data class TodayCourseRes(
    @SerializedName("msg") val message: String,
    //  @SerializedName("issj") val isDataValid: Boolean,
    @SerializedName("code") val code: Int,
    //  @SerializedName("isOpen") val isOpen: Boolean,
    @SerializedName("kbList") val courseList: List<CourseEntity>
)

@Serializable
@JsonAdapter(CourseJsonAdapter::class)
data class CourseEntity(
    @SerializedName("ps") private val sortString: String, // 排序
    @SerializedName("qssj") private val startTimeString: String, // 开始时间
    @SerializedName("jssj") private val endTimeString: String, // 结束时间
    @SerializedName("qsrq") private val startDateString: String, // 起始日期
    @SerializedName("jsrq") private val endDateString: String, // 结束日期
    @SerializedName("khfsmc") val assessmentMethod: String, // 考核方式
    @SerializedName("jxbrs") val totalStudents: Int, // 上课人数
    @SerializedName("jxhjmc") val teachingEnvironment: String, // 理论 实验
    @SerializedName("kcmc") val courseName: String, // 课程名称
    @SerializedName("kcywmc") val courseEnglishName: String? = null, // 课程英文名称
    @SerializedName("teaxms") val teacherName: String? = null, // 教师
    @SerializedName("jxbmc") val className: String, // 上课班级
    @SerializedName("jxcdmc") val classroomName: String? = null, // 上课地点
    @SerializedName("jcdm") val classTimeCode: String, // 节次代码
    @SerializedName("jzwmc") val buildingName: String? = null, // 教学楼
    @SerializedName("xmmc") val projectName: String? = null, // 项目名称
    @SerializedName("jcdm2") val classTimeCodeDetailed: String, // 节次代码2
    @SerializedName("szxqmc") val campus: String? = null, // 所在校区
    @SerializedName("xq") val dayOfWeekString: String, // 星期（1~7）
    @SerializedName("xnxqmc") val termString: String, // 学年学期名称
    @SerializedName("zc") val weekIndexString: String, // 周次（表示在第几周的课）
) {
    val startTime: LocalTime
        get() = LocalTime.parse(startTimeString)

    val endTime: LocalTime
        get() = LocalTime.parse(endTimeString)

    val hasValidTime: Boolean
        get() = runCatching { startTime.isBefore(endTime) }.getOrDefault(false)

    val startDate: LocalDate
        get() = LocalDate.parse(startDateString)

    val endDate: LocalDate
        get() = LocalDate.parse(endDateString)

    val sortNumber: Int
        get() = sortString.toIntOrNull() ?: sessionList.firstOrNull() ?: Int.MAX_VALUE

    val sessionList: List<Int>
        get() = classTimeCodeDetailed.split(",").mapNotNull { it.trim().toIntOrNull() }

    val dayOfWeek: Int
        get() = dayOfWeekString.toIntOrNull() ?: 0

    val weekIndex: Int
        get() = weekIndexString.toIntOrNull() ?: 0
}

// Gson's reflective adapter can bypass Kotlin constructors and leave non-null
// strings null. Use the same constructor for kbList and today's Retrofit response.
internal class CourseJsonAdapter : JsonDeserializer<CourseEntity> {
    override fun deserialize(
        json: JsonElement,
        typeOfT: Type,
        context: JsonDeserializationContext
    ): CourseEntity {
        val obj = json.asJsonObject
        fun text(key: String) = obj.get(key)?.takeIf { it.isJsonPrimitive }?.asString
        val periods = text("jcdm2").orEmpty().ifBlank {
            val start = text("ps")?.toIntOrNull()
            val end = text("pe")?.toIntOrNull()
            if (start != null && end != null && start in 1..10 && end in start..10)
                (start..end).joinToString(",")
            else ""
        }
        return CourseEntity(
            sortString = text("ps").orEmpty(),
            startTimeString = text("qssj").orEmpty(),
            endTimeString = text("jssj").orEmpty(),
            startDateString = text("qsrq").orEmpty(),
            endDateString = text("jsrq").orEmpty(),
            assessmentMethod = text("khfsmc").orEmpty(),
            totalStudents = text("jxbrs")?.toIntOrNull() ?: 0,
            teachingEnvironment = text("jxhjmc").orEmpty(),
            courseName = text("kcmc").orEmpty().ifBlank { "未命名课程" },
            courseEnglishName = text("kcywmc"),
            teacherName = text("teaxms"),
            className = text("jxbmc").orEmpty(),
            classroomName = text("jxcdmc"),
            classTimeCode = text("jcdm").orEmpty(),
            buildingName = text("jzwmc"),
            projectName = text("xmmc"),
            classTimeCodeDetailed = periods,
            campus = text("szxqmc"),
            dayOfWeekString = text("xq").orEmpty(),
            termString = text("xnxqmc").orEmpty(),
            weekIndexString = text("zc").orEmpty()
        )
    }
}

data class CourseSchedulePost(
    val zc: String = "", // 周次（第几周 或者 all）
    val jc: String = ""  // 节次
)

// 智慧教务的课表数据类
data class CourseScheduleEntity(
    @SerializedName("msg") val message: String,
    @SerializedName("code") val code: Int,
    @SerializedName("zc") private val weekString: String,
    @SerializedName("minzc") val minWeek: String,
    @SerializedName("maxzc") val maxWeek: String,
    @SerializedName("curDay") private val weekday: String,
    @SerializedName("xnxqdm") val termCode: String,
    @SerializedName("kbList") private val courseScheduleString: String,
    @SerializedName("rq") private val dateString: String? = "",
) {
    val courseSchedule: CourseScheduleData
        get() {
            val type = object : TypeToken<CourseScheduleData>() {}.type
            // Let the repository report malformed JSON instead of replacing the cache with an empty week.
            return requireNotNull(Gson().fromJson<CourseScheduleData>(courseScheduleString, type))
        }

    fun byWeekAndDay(): List<List<List<CourseEntity>>> {
        val weeks = maxWeek.toInt()
        require(weeks > 0)
        val result = List(weeks) { List(7) { mutableListOf<CourseEntity>() } }
        var received = false
        var placed = false
        for (slots in courseSchedule) {
            for (courses in slots.values) {
                for (course in courses) {
                    received = true
                    val day = result.getOrNull(course.weekIndex - 1)
                        ?.getOrNull(course.dayOfWeek - 1) ?: continue
                    day.add(course)
                    placed = true
                }
            }
        }
        require(!received || placed) { "课程周次或星期无效，已保留本地课表" }
        return result
    }

    // 周次
    val weekIndex: Int
        get() = weekString.toIntOrNull() ?: 0

    // 若是本周的则为今天的日期，若非本周返回周一的日期
    val date: LocalDate
        get() = LocalDate.parse(dateString)

    // 今天周几，若非本周返回0
    val dayOfWeek: Int
        get() = weekday.toIntOrNull() ?: 1
}

typealias CourseScheduleData = ArrayList<Map<String, List<CourseEntity>>> // 节次 to 课程列表


// 教务系统的课表数据类
data class CourseScheduleJWCEntity(
    @SerializedName("code") val code: Int,
    @SerializedName("data") private val _data: JsonElement?,
    @SerializedName("message") val message: String
) {
    val data: List<CourseInfoEntity>
        get() {
            if (_data != null && _data.isJsonArray) {
                return try {
                    val type = object : TypeToken<List<CourseInfoEntity>>() {}.type
                    Gson().fromJson(_data, type)
                } catch (e: Exception) {
                    Log.e("CourseScheduleJWCEntity", "解析课程表失败: ${e.message}")
                    emptyList()
                }
            }
            return emptyList()
        }
}

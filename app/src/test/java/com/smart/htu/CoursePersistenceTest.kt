package com.smart.htu

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.smart.htu.api.module.CourseEntity
import com.smart.htu.api.module.CourseScheduleEntity
import com.smart.htu.api.module.TodayCourseRes
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalTime

class CoursePersistenceTest {
    private val gson = Gson()
    private val full = JsonParser.parseString("""
        {"ps":"1","qssj":"08:00","jssj":"09:40","qsrq":"2026-12-21","jsrq":"2026-12-21",
         "khfsmc":"考试","jxbrs":36,"jxhjmc":"理论","kcmc":"数学","jxbmc":"一班",
         "jcdm":"0102","jcdm2":"1,2","xq":"1","xnxqmc":"第一学期","zc":"2","teaxms":null}
    """).asJsonObject

    private fun persist(course: JsonObject): CourseEntity {
        val payload = JsonObject().apply { addProperty("kbList", """[{"0102":[$course,$full]}]""") }
        val courses = gson.fromJson(payload, CourseScheduleEntity::class.java)
            .courseSchedule.single().getValue("0102")
        val tables = mapOf("我的课表" to listOf(listOf(courses)))
        val encoded = Json.encodeToString(tables)
        val restored = Json.decodeFromString<Map<String, List<List<List<CourseEntity>>>>>(encoded)
        assertEquals(tables, restored)
        val day = restored.getValue("我的课表").single().single()
        assertEquals(2, day.size)
        assertEquals("数学", day.last().courseName)
        assertEquals(LocalTime.of(8, 0), day.last().startTime)
        return day.first()
    }

    @Test fun missingAssessmentDoesNotCrashCacheWrite() {
        val course = persist(full.deepCopy().apply { remove("khfsmc") })
        assertEquals("", course.assessmentMethod)
        assertEquals("数学", course.courseName)
        assertNull(course.teacherName)
    }

    @Test fun nullOrOmittedFieldsRoundTripWithoutLosingOtherCourses() {
        for (key in full.keySet()) {
            persist(full.deepCopy().apply { add(key, com.google.gson.JsonNull.INSTANCE) })
            persist(full.deepCopy().apply { remove(key) })
        }
    }

    @Test fun todayAndScheduleHandleNumericFieldsAndNullMetadata() {
        val item = full.deepCopy().apply {
            addProperty("ps", 1)
            addProperty("xq", 1)
            addProperty("zc", 2)
            add("jxbmc", com.google.gson.JsonNull.INSTANCE)
            remove("jxhjmc")
        }
        val response = gson.fromJson("""{"kbList":[$item]}""", TodayCourseRes::class.java)
        val course = response.courseList.single()
        assertEquals(persist(item), course)
        assertEquals(1, course.sortNumber)
        assertEquals(2, course.weekIndex)
        assertEquals(1, course.dayOfWeek)
        assertEquals("", course.className)
        assertEquals(listOf(1, 2), course.sessionList)
    }

    @Test fun incompleteRowsDoNotBreakWeekPlacementAndCache() {
        val partial = full.deepCopy().apply {
            remove("ps")
            remove("qssj")
            remove("khfsmc")
            addProperty("zc", 1)
        }
        val bad = full.deepCopy().apply { addProperty("xq", 8) }
        val payload = JsonObject().apply {
            addProperty("maxzc", "2")
            addProperty("kbList", """[{"0102":[$bad,$partial,$full]}]""")
        }
        val table = gson.fromJson(payload, CourseScheduleEntity::class.java).byWeekAndDay()
        val encoded = Json.encodeToString(mapOf("我的课表" to table))
        val restored = Json.decodeFromString<Map<String, List<List<List<CourseEntity>>>>>(encoded)
        val weeks = restored.getValue("我的课表")
        assertEquals(2, weeks.size)
        assertEquals(7, weeks.first().size)
        assertFalse(weeks[0][0].single().hasValidTime)
        assertEquals(1, weeks[0][0].single().sortNumber)
        assertTrue(weeks[1][0].single().hasValidTime)
    }

    @Test fun noValidPositionDoesNotProduceAnEmptyReplacement() {
        val payload = JsonObject().apply {
            addProperty("maxzc", 2)
            addProperty("kbList", """[{"0102":[{"zc":null,"xq":1}]}]""")
        }
        val response = gson.fromJson(payload, CourseScheduleEntity::class.java)
        assertThrows(IllegalArgumentException::class.java) { response.byWeekAndDay() }
    }

    @Test fun sectionRangeCanReplaceMissingDetails() {
        val course = persist(full.deepCopy().apply {
            remove("jcdm2")
            addProperty("pe", 2)
        })
        assertEquals(listOf(1, 2), course.sessionList)
    }
}

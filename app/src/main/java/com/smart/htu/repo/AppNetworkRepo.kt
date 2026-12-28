package com.smart.htu.repo

import android.util.Log
import com.smart.htu.api.module.ConfigEntity
import com.smart.htu.api.module.CourseEntity
import com.smart.htu.api.module.FeedbackEntity
import com.smart.htu.api.module.FeedbackRes
import com.smart.htu.api.module.HolidayEntity
import com.smart.htu.api.module.NoticeRes
import com.smart.htu.api.module.ShareCourseEntity
import com.smart.htu.api.module.UpdateRes
import com.smart.htu.api.module.VersionEntity
import com.smart.htu.api.network.AppService
import kotlinx.coroutines.CancellationException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppNetworkRepo @Inject constructor(
    private val appService: AppService
) {

    suspend fun shareCourseService(courseData: String): Result<String> {
        try {
            val res = appService.shareCourse(ShareCourseEntity(courseData))
            return when (res.code()) {
                200 -> {
                    val body = res.body()
                    if (body != null) {
                        if (body.code == 200) {
                            Result.success(body.data.shareCode)
                        } else {
                            Result.failure(Exception(body.message))
                        }
                    } else {
                        Result.failure(Exception("获取失败，请稍后重试，错误码：${res.code()}"))
                    }
                }

                else -> {
                    Result.failure(Exception("获取失败，请稍后重试，错误码：${res.code()}"))
                }
            }
        } catch (e: IOException) {
            return Result.failure(IOException("暂时无法分享课表，可先导出为 ICS 文件", e))
        } catch (e: Exception) {
            return Result.failure(e)
        }
    }

    suspend fun importSharedCourseService(shareCode: String): Result<Pair<String, List<List<List<CourseEntity>>>>> {
        try {
            val res = appService.importSharedCourse(shareCode)
            val body = res.body()
            return when (res.code()) {
                200 -> {
                    if (body != null) {
                        if (body.code == 200) {
                            Result.success(shareCode to body.courseScheduleData)
                        } else {
                            Result.failure(Exception(body.message))
                        }
                    } else {
                        Result.failure(Exception("请稍后重试，错误码：${res.code()}"))
                    }
                }

                else -> {
                    Result.failure(Exception("请稍后重试，错误码：${res.code()}"))
                }
            }
        } catch (e: IOException) {
            return Result.failure(IOException("暂时无法连接课表分享服务，请稍后重试", e))
        } catch (e: Exception) {
            return Result.failure(e)
        }
    }

    suspend fun configService(): Result<ConfigEntity> {
        try {
            val res = appService.getConfig()
            return when (res.code()) {
                200 -> {
                    val body = res.body()
                    if (body != null) {
                        Result.success(body.data)
                    } else {
                        Result.failure(Exception("获取失败，请稍后重试，错误码：${res.code()}"))
                    }
                }

                else -> {
                    Result.failure(Exception("获取失败，请稍后重试，错误码：${res.code()}"))
                }
            }
        } catch (e: Exception) {
            return Result.failure(e)
        }
    }

    suspend fun feedbackService(content: FeedbackEntity): Result<FeedbackRes> {
        try {
            val res = appService.feedback(content)
            Log.e("TAG666 ", "feedbackService: $res")
            return when (res.code()) {
                200 -> {
                    val body = res.body()
                    if (body != null) {
                        if (body.data) Result.success(body)
                        else Result.failure(Exception(body.message))
                    } else {
                        Result.failure(Exception("提交失败，请稍后重试，错误码：${res.code()}"))
                    }
                }

                else -> {
                    Result.failure(Exception("提交失败，请稍后重试，错误码：${res.code()}"))
                }
            }
        } catch (e: IOException) {
            return Result.failure(IOException("无法确认提交结果，可发邮件至 xbh0704@outlook.com", e))
        } catch (e: Exception) {
            return Result.failure(e)
        }
    }

    suspend fun holidayService(date: String): Result<HolidayEntity> {
        try {
            val res = appService.getHoliday(date)
            return when (res.code()) {
                200 -> {
                    val body = res.body()
                    if (body != null) {
                        Result.success(body.data)
                    } else {
                        Result.failure(Exception("获取失败，请稍后重试，错误码：${res.code()}"))
                    }
                }

                else -> {
                    Result.failure(Exception("获取失败，请稍后重试，错误码：${res.code()}"))
                }
            }
        } catch (e: Exception) {
            return Result.failure(e)
        }
    }

    suspend fun updateService(version: VersionEntity = VersionEntity()): Result<UpdateRes> {
        try {
            val update = appService.getUpdate(version).body()
            if (update != null && update.code == 200 && update.data.versionCode > 0) {
                return Result.success(update)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The public release feed is independent of the app server.
        }
        return try {
            Result.success(appService.getLatestRelease().toUpdate(version.versionCode))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IOException("暂时无法检查更新，请稍后重试", e))
        }
    }

    suspend fun getNotice(): Result<NoticeRes> {
        try {
            val res = appService.getNotice()
            return when (res.code()) {
                200 -> {
                    val noticeRes = res.body()
                    if (noticeRes != null) {
                        Result.success(noticeRes)
                    } else {
                        Result.failure(Exception("null"))
                    }
                }

                else -> {
                    Result.failure(Exception("获取失败，请稍后重试，错误码：${res.code()}"))
                }
            }
        } catch (e: Exception) {
            return Result.failure(e)
        }
    }

}

import type { CourseMemberResponse, CourseResponse, LiveSessionSnapshot, LiveSessionSummary, QuestionCreateRequest, QuestionResponse, VideoSummary } from '../types'
import { request } from './client'

export const getMyCourses = () => request<CourseResponse[]>('/courses')
export const getCourse = (courseId: number) => request<CourseResponse>(`/courses/${courseId}`)
export const getCourseMembers = (courseId: number) => request<CourseMemberResponse[]>(`/courses/${courseId}/members`)
export const createCourse = (title: string, description: string) => request<CourseResponse>('/courses', {
  method: 'POST', body: JSON.stringify({ title: title.trim(), description: description.trim() || null }),
})
export const joinCourse = (joinCode: string) => request<CourseResponse>('/courses/join', {
  method: 'POST', body: JSON.stringify({ joinCode: joinCode.trim().toUpperCase() }),
})

export const getLiveSessions = (courseId: number) => request<LiveSessionSummary[]>(`/live-sessions?courseId=${courseId}`)
export const getLiveSession = (sessionId: number) => request<LiveSessionSnapshot>(`/live-sessions/${sessionId}`)
export async function getActiveLiveSession(courses: CourseResponse[]): Promise<LiveSessionSummary | null> {
  const activeCourse = courses.find((course) => course.activeSessionId !== null)
  if (!activeCourse) return null
  const sessions = await getLiveSessions(activeCourse.courseId)
  return sessions.find((session) => session.sessionId === activeCourse.activeSessionId) ?? null
}

export const getVideos = (courseId: number) => request<VideoSummary[]>(`/videos?courseId=${courseId}`)
export const getQuestions = (videoId: number) => request<QuestionResponse[]>(`/videos/${videoId}/questions`)
export const createQuestion = (videoId: number, body: QuestionCreateRequest) => request<QuestionResponse>(`/videos/${videoId}/questions`, {
  method: 'POST', body: JSON.stringify(body),
})
export const deleteQuestion = (questionId: number) => request<void>(`/questions/${questionId}`, { method: 'DELETE' })

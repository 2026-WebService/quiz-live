import type { ChatMessages, CourseMemberResponse, CourseResponse, LiveSessionSnapshot, LiveSessionSummary, Playback, QuestionCreateRequest, QuestionResponse, QuizResults, Replay, SubmissionCreated, SubmissionDetail, SubmissionResult, SubmissionSummary, VideoResponse, VideoStatusResponse, VideoSummary, Language } from '../types'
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
  const activeCourses = courses.filter((course) => course.activeSessionId !== null)
  const sessions = await Promise.all(activeCourses.map((course) => getLiveSessions(course.courseId)))
  return sessions.flatMap((list, index) => list.filter((session) => session.sessionId === activeCourses[index].activeSessionId))
    .sort((a, b) => b.createdAt.localeCompare(a.createdAt))[0] ?? null
}

export const getVideos = (courseId: number) => request<VideoSummary[]>(`/videos?courseId=${courseId}`)
export const getQuestions = (videoId: number) => request<QuestionResponse[]>(`/videos/${videoId}/questions`)
export const createQuestion = (videoId: number, body: QuestionCreateRequest) => request<QuestionResponse>(`/videos/${videoId}/questions`, {
  method: 'POST', body: JSON.stringify(body),
})
export const deleteQuestion = (questionId: number) => request<void>(`/questions/${questionId}`, { method: 'DELETE' })
export const updateQuestion = (questionId: number, question: QuestionCreateRequest) => {
  const body: Partial<QuestionCreateRequest> = { ...question }
  delete body.type
  return request<QuestionResponse>(`/questions/${questionId}`, { method: 'PUT', body: JSON.stringify(body) })
}

export const uploadVideo = (courseId: number, file: File, title: string, description: string) => {
  const body = new FormData()
  body.append('courseId', String(courseId)); body.append('file', file); body.append('title', title)
  if (description.trim()) body.append('description', description.trim())
  return request<{ videoId: number; status: VideoSummary['status'] }>('/videos', { method: 'POST', body })
}
export const getVideo = (videoId: number) => request<VideoResponse>(`/videos/${videoId}`)
export const getVideoStatus = (videoId: number) => request<VideoStatusResponse>(`/videos/${videoId}/status`)
export const deleteVideo = (videoId: number) => request<void>(`/videos/${videoId}`, { method: 'DELETE' })

export const createLiveSession = (videoId: number, scheduledStartAt?: string) => request<LiveSessionSummary>('/live-sessions', { method: 'POST', body: JSON.stringify({ videoId, ...(scheduledStartAt ? { scheduledStartAt } : {}) }) })
export const createVodSession = (videoId: number, availableUntil: string, availableFrom?: string) => request<LiveSessionSummary>('/live-sessions', {
  method: 'POST', body: JSON.stringify({ videoId, mode: 'VOD', availableUntil, ...(availableFrom ? { scheduledStartAt: availableFrom } : {}) }),
})
export const startLiveSession = (sessionId: number) => request<LiveSessionSnapshot>(`/live-sessions/${sessionId}/start`, { method: 'POST' })
export const controlPlayback = (sessionId: number, action: 'PLAY' | 'PAUSE' | 'SEEK', positionSec: number) => request<Playback>(`/live-sessions/${sessionId}/playback`, { method: 'POST', body: JSON.stringify({ action, positionSec }) })
export const openLiveQuiz = (sessionId: number, questionId: number) => request<{ liveQuizId: number }>(`/live-sessions/${sessionId}/quizzes`, { method: 'POST', body: JSON.stringify({ questionId }) })
export const closeLiveQuiz = (liveQuizId: number) => request<void>(`/live-quizzes/${liveQuizId}/close`, { method: 'POST' })
export const endLiveSession = (sessionId: number) => request<void>(`/live-sessions/${sessionId}/end`, { method: 'POST' })

export const submitChoice = (quizId: number, choiceIndex: number) => request<SubmissionCreated>(`/live-quizzes/${quizId}/submissions`, { method: 'POST', body: JSON.stringify({ choiceIndex }) })
export const submitCode = (quizId: number, language: Language, sourceCode: string) => request<SubmissionCreated>(`/live-quizzes/${quizId}/submissions`, { method: 'POST', body: JSON.stringify({ language, sourceCode }) })
export const submitDrawing = (quizId: number, image: File) => { const body = new FormData(); body.append('image', image); return request<SubmissionCreated>(`/live-quizzes/${quizId}/submissions`, { method: 'POST', body }) }
export const getSubmissionResult = (submissionId: number) => request<SubmissionResult>(`/submissions/${submissionId}/result`)
export const getMySubmission = (quizId: number) => request<SubmissionDetail>(`/live-quizzes/${quizId}/submissions/me`)
export const getSubmissions = (quizId: number) => request<SubmissionSummary[]>(`/live-quizzes/${quizId}/submissions`)
export const getQuizResults = (quizId: number) => request<QuizResults>(`/live-quizzes/${quizId}/results`)
export const getSubmission = (submissionId: number) => request<SubmissionDetail>(`/submissions/${submissionId}`)
export const reviewDrawing = (submissionId: number, score: number, comment: string) => request<unknown>(`/submissions/${submissionId}/review`, { method: 'PUT', body: JSON.stringify({ score, comment }) })

export const getChatMessages = (sessionId: number, afterId?: number) => request<ChatMessages>(`/live-sessions/${sessionId}/chat-messages${afterId ? `?afterId=${afterId}` : ''}`)
export const getReplay = (sessionId: number) => request<Replay>(`/live-sessions/${sessionId}/replay`)
export const practiceChoice = (quizId: number, choiceIndex: number) => request<{ correct: boolean }>(`/live-quizzes/${quizId}/practice`, { method: 'POST', body: JSON.stringify({ choiceIndex }) })
export const practiceCode = (quizId: number, language: Language, sourceCode: string) => request<{ practiceRunId: string }>(`/live-quizzes/${quizId}/practice`, { method: 'POST', body: JSON.stringify({ language, sourceCode }) })
export const getPracticeRun = (id: string) => request<{ status: string; result: SubmissionResult['result'] }>(`/practice-runs/${id}`)

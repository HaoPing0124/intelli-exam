import axios from 'axios'

export interface Envelope<T> {
  code: string
  message: string
  data: T
  traceId: string
}
export type Page<T> = { items: T[]; total: number; page: number; size: number }

export const http = axios.create({ baseURL: '/api/v1', timeout: 12000 })
export class RequestError extends Error {
  constructor(
    message: string,
    readonly code: string,
    readonly traceId?: string,
    readonly data?: unknown,
  ) {
    super(message)
  }
}

export function normalizeError(err: unknown): RequestError {
  if (err instanceof RequestError) return err
  if (axios.isAxiosError<Envelope<unknown>>(err)) {
    const body = err.response?.data
    if (body?.code && body.message) {
      return new RequestError(body.message, body.code, body.traceId, body.data)
    }
    if (err.code === 'ECONNABORTED') return new RequestError('请求超时，请检查操作结果', 'TIMEOUT')
  }
  return new RequestError('暂时无法连接服务，请检查网络后重试', 'NETWORK')
}

export async function get<T>(url: string, params?: object) {
  const response = await http.get<Envelope<T>>(url, { params })
  return response.data.data
}
export async function post<T>(url: string, data?: unknown, headers?: Record<string, string>) {
  const response = await http.post<Envelope<T>>(url, data, {
    headers,
    timeout:
      url === '/users/import' || url.startsWith('/imports/')
        ? 90000
        : url.endsWith('/rubric-advice')
          ? 65000
          : 12000,
  })
  return response.data.data
}
export async function put<T>(url: string, data: unknown) {
  return (await http.put<Envelope<T>>(url, data)).data.data
}

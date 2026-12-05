import axios, { AxiosRequestConfig, AxiosResponse } from 'axios'
export const api=axios.create({baseURL:import.meta.env.VITE_API_URL || 'http://localhost:8087/api'})
api.interceptors.request.use(c=>{const t=localStorage.getItem('sc_token');if(t)c.headers.Authorization=`Bearer ${t}`;return c})

const pendingGets = new Map<string, Promise<AxiosResponse>>()
export function getOnce<T=any>(url:string,config?:AxiosRequestConfig):Promise<AxiosResponse<T>>{
  const key=JSON.stringify([url,config?.params,localStorage.getItem('sc_token')])
  const existing=pendingGets.get(key)
  if(existing)return existing as Promise<AxiosResponse<T>>

  const request=api.get<T>(url,config).then(
    response=>{if(pendingGets.get(key)===request)pendingGets.delete(key);return response},
    error=>{if(pendingGets.get(key)===request)pendingGets.delete(key);throw error}
  )
  pendingGets.set(key,request)
  return request
}
export function setToken(t:string){localStorage.setItem('sc_token',t)}
export function clearToken(){localStorage.removeItem('sc_token')}

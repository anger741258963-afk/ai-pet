using System;
using System.Collections;
using System.Text;
using UnityEngine;
using UnityEngine.Networking;

namespace VirtualAIPet
{
    public sealed class PetApiClient : MonoBehaviour
    {
        [SerializeField] private string baseUrl = "http://127.0.0.1:8080/api";
        [SerializeField] private int timeoutSeconds = 10;
        public string AccessToken { get; set; }

        public IEnumerator Get<T>(string path, Action<T> success, Action<string> failure)
        {
            using UnityWebRequest request = UnityWebRequest.Get(baseUrl + path);
            yield return Send(request, success, failure);
        }

        public IEnumerator Post<TRequest, TResponse>(string path, TRequest body,
            Action<TResponse> success, Action<string> failure)
        {
            string payload = JsonUtility.ToJson(body);
            using UnityWebRequest request = new UnityWebRequest(baseUrl + path, UnityWebRequest.kHttpVerbPOST);
            request.uploadHandler = new UploadHandlerRaw(Encoding.UTF8.GetBytes(payload));
            request.downloadHandler = new DownloadHandlerBuffer();
            request.SetRequestHeader("Content-Type", "application/json");
            yield return Send(request, success, failure);
        }

        private IEnumerator Send<T>(UnityWebRequest request, Action<T> success, Action<string> failure)
        {
            if (!string.IsNullOrWhiteSpace(AccessToken)) request.SetRequestHeader("Authorization", "Bearer " + AccessToken);
            request.timeout = timeoutSeconds;
            yield return request.SendWebRequest();

            if (request.result != UnityWebRequest.Result.Success)
            {
                failure?.Invoke(ReadError(request));
                yield break;
            }

            try
            {
                T result = JsonUtility.FromJson<T>(request.downloadHandler.text);
                if (result == null)
                {
                    failure?.Invoke("服务返回了空数据");
                    yield break;
                }
                success?.Invoke(result);
            }
            catch (Exception exception)
            {
                Debug.LogException(exception);
                failure?.Invoke("返回数据无法解析，请稍后重试");
            }
        }

        private static string ReadError(UnityWebRequest request)
        {
            string body = request.downloadHandler?.text;
            if (!string.IsNullOrWhiteSpace(body))
            {
                try
                {
                    ApiError error = JsonUtility.FromJson<ApiError>(body);
                    if (!string.IsNullOrWhiteSpace(error?.message)) return error.message;
                }
                catch (Exception)
                {
                    // Fall through to Unity's transport error.
                }
            }
            return request.result == UnityWebRequest.Result.ConnectionError
                ? "无法连接湖边小屋服务，请确认服务端已启动"
                : request.error;
        }
    }
}

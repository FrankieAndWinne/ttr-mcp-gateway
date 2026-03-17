import streamlit as st
import requests
import sseclient
import json
import uuid
import os

BACKEND_URL = os.getenv("BACKEND_URL", "http://localhost:8080")

st.set_page_config(page_title="MCP Gateway", page_icon="🤖", layout="wide")
st.title("MCP Gateway — Chat")

if "session_id" not in st.session_state:
    st.session_state.session_id = str(uuid.uuid4())
if "messages" not in st.session_state:
    st.session_state.messages = []
if "token" not in st.session_state:
    st.session_state.token = os.getenv("DEV_TOKEN", "")

with st.sidebar:
    st.header("Settings")
    st.session_state.token = st.text_input("Bearer Token", value=st.session_state.token, type="password")
    if st.button("Clear Chat"):
        try:
            requests.delete(
                f"{BACKEND_URL}/api/chat/session",
                params={"sessionId": st.session_state.session_id},
                headers={"Authorization": f"Bearer {st.session_state.token}"}
            )
        except Exception:
            pass
        st.session_state.messages = []
        st.session_state.session_id = str(uuid.uuid4())
        st.rerun()

for msg in st.session_state.messages:
    with st.chat_message(msg["role"]):
        st.markdown(msg["content"])

if prompt := st.chat_input("Ask me anything..."):
    st.session_state.messages.append({"role": "user", "content": prompt})
    with st.chat_message("user"):
        st.markdown(prompt)

    with st.chat_message("assistant"):
        placeholder = st.empty()
        full_response = ""

        try:
            response = requests.post(
                f"{BACKEND_URL}/api/chat",
                json={"message": prompt, "sessionId": st.session_state.session_id},
                headers={
                    "Authorization": f"Bearer {st.session_state.token}",
                    "Accept": "text/event-stream"
                },
                stream=True
            )
            response.raise_for_status()
            client = sseclient.SSEClient(response)

            for event in client.events():
                data = json.loads(event.data)
                if data["type"] == "text":
                    full_response += data.get("content", "")
                    placeholder.markdown(full_response + "▌")
                elif data["type"] == "tool_call":
                    tool_info = f"\n\n> 🔧 Calling tool: `{data.get('tool', '')}`\n\n"
                    full_response += tool_info
                    placeholder.markdown(full_response + "▌")
                elif data["type"] == "error":
                    full_response += f"\n\n⚠️ {data.get('content', 'Unknown error')}"
                    placeholder.markdown(full_response)
                elif data["type"] == "done":
                    placeholder.markdown(full_response)

        except requests.exceptions.HTTPError as e:
            if e.response.status_code == 401:
                full_response = "⚠️ Authentication failed. Please check your token."
            elif e.response.status_code == 403:
                full_response = "⚠️ Access denied. You are not in an authorized AD group."
            else:
                full_response = f"⚠️ Error: {e}"
            placeholder.markdown(full_response)
        except Exception as e:
            full_response = f"⚠️ Connection error: {e}"
            placeholder.markdown(full_response)

    st.session_state.messages.append({"role": "assistant", "content": full_response})

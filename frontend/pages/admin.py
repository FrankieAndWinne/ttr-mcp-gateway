import streamlit as st
import requests
import os

BACKEND_URL = os.getenv("BACKEND_URL", "http://localhost:8080")

st.set_page_config(page_title="MCP Gateway Admin", page_icon="⚙️", layout="wide")
st.title("MCP Gateway — Admin")

token = st.session_state.get("token", os.getenv("DEV_TOKEN", ""))
headers = {"Authorization": f"Bearer {token}"}


def api_get(path):
    resp = requests.get(f"{BACKEND_URL}{path}", headers=headers)
    resp.raise_for_status()
    return resp.json()


def api_post(path, data=None):
    resp = requests.post(f"{BACKEND_URL}{path}", json=data, headers=headers)
    resp.raise_for_status()
    return resp.json()


def api_delete(path):
    resp = requests.delete(f"{BACKEND_URL}{path}", headers=headers)
    resp.raise_for_status()


tab_servers, tab_groups, tab_tools, tab_audit = st.tabs(
    ["MCP Servers", "Allowed Groups", "Built-in Tools", "Audit Logs"]
)

with tab_servers:
    st.subheader("Registered MCP Servers")
    try:
        servers = api_get("/api/admin/mcp-servers")
        for s in servers:
            col1, col2, col3, col4 = st.columns([3, 2, 1, 1])
            col1.write(f"**{s['name']}** — {s.get('description', '')}")
            col2.write(f"`{s['url']}`")
            col3.write(f"{'✅' if s['enabled'] else '❌'} {s['transportType']}")
            if col4.button("Remove", key=f"rm-{s['id']}"):
                api_delete(f"/api/admin/mcp-servers/{s['id']}")
                st.rerun()
    except Exception as e:
        st.error(f"Failed to load servers: {e}")

    st.divider()
    st.subheader("Register New Server")
    with st.form("register_server"):
        name = st.text_input("Name")
        url = st.text_input("URL")
        transport = st.selectbox("Transport", ["SSE", "STREAMABLE_HTTP"])
        desc = st.text_area("Description")
        if st.form_submit_button("Register"):
            try:
                result = api_post("/api/admin/mcp-servers", {
                    "name": name, "url": url, "transportType": transport,
                    "description": desc, "enabled": True
                })
                st.success(f"Registered: {result['name']}")
                st.rerun()
            except Exception as e:
                st.error(f"Failed: {e}")

with tab_groups:
    st.subheader("Allowed AD Groups")
    try:
        groups = api_get("/api/admin/allowed-groups")
        for g in groups:
            col1, col2 = st.columns([4, 1])
            col1.write(f"**{g['groupName']}** — {g.get('description', '')}")
            if col2.button("Remove", key=f"rmg-{g['id']}"):
                api_delete(f"/api/admin/allowed-groups/{g['id']}")
                st.rerun()
    except Exception as e:
        st.error(f"Failed to load groups: {e}")

    st.divider()
    with st.form("add_group"):
        group_name = st.text_input("AD Group Name")
        group_desc = st.text_input("Description")
        if st.form_submit_button("Add Group"):
            try:
                api_post("/api/admin/allowed-groups", {
                    "groupName": group_name, "description": group_desc
                })
                st.success(f"Added group: {group_name}")
                st.rerun()
            except Exception as e:
                st.error(f"Failed: {e}")

with tab_tools:
    st.subheader("Built-in Tool Configurations")
    try:
        tools = api_get("/api/admin/tools")
        for t in tools:
            st.write(f"**{t['toolName']}** — {'✅ Enabled' if t['enabled'] else '❌ Disabled'}")
    except Exception as e:
        st.error(f"Failed to load tools: {e}")

with tab_audit:
    st.subheader("Audit Logs")
    col1, col2 = st.columns(2)
    user_filter = col1.text_input("Filter by User ID", "")
    try:
        params = f"?size=20"
        if user_filter:
            params += f"&userId={user_filter}"
        logs = api_get(f"/api/admin/audit-logs{params}")
        content = logs.get("content", [])
        for log in content:
            with st.expander(
                f"{log.get('userName', 'Unknown')} — {log.get('userMessage', '')[:80]}... "
                f"({log.get('createdAt', '')})"
            ):
                st.write(f"**User:** {log.get('userEmail', '')}")
                st.write(f"**Message:** {log.get('userMessage', '')}")
                st.write(f"**Response:** {log.get('aiResponse', 'N/A')}")
                detail = api_get(f"/api/admin/audit-logs/{log['id']}")
                invocations = detail.get("toolInvocations", [])
                if invocations:
                    st.write("**Tool Calls:**")
                    for inv in invocations:
                        st.write(f"- `{inv['toolName']}` ({inv['toolSource']}) "
                                 f"— {inv['status']} in {inv.get('durationMs', '?')}ms")
    except Exception as e:
        st.error(f"Failed to load audit logs: {e}")

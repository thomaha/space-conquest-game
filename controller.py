import os
import re
from pathlib import Path
from openai import OpenAI

class SpaceConquestController:
    def __init__(self, project_root: str):
        self.project_root = Path(project_root)
        self.readme_path = self.project_root / "README.md"
        self.active_state_path = self.project_root / "docs" / "ACTIVE_STATE.md"

        self.client = OpenAI()

        if not self.active_state_path.exists():
            self.active_state_path.parent.mkdir(parents=True, exist_ok=True)
            self.active_state_path.write_text("# Active Task State\n- No current active tasks.")

    def extract_linked_docs(self) -> dict:
        if not self.readme_path.exists():
            return {}
        content = self.readme_path.read_text(encoding='utf-8', errors='ignore')
        matches = re.findall(r'\[([^\]]+)\]\(([^)]+\.md)\)', content)
        doc_map = {}
        for text, rel_path in matches:
            full_path = self.project_root / rel_path.lstrip('/')
            if full_path.exists():
                doc_map[text.lower()] = {
                    "path": full_path,
                    "title": text,
                    "content": full_path.read_text(encoding='utf-8', errors='ignore')
                }
        return doc_map

    def find_file_by_name(self, filename_keyword: str) -> str:
        """Finds any code files containing a keyword and returns its full content."""
        valid_extensions = {'.java', '.cs', '.py', '.go', '.cpp', '.h'}
        for root, dirs, files in os.walk(self.project_root):
            dirs[:] = [d for d in dirs if d not in {'.git', '.idea', 'build', 'out', 'docs'}]
            for file in files:
                if any(file.endswith(ext) for ext in valid_extensions):
                    if filename_keyword.lower() in file.lower():
                        file_path = Path(root) / file
                        try:
                            return f"--- FILE SOURCE: {file_path.relative_to(self.project_root)} ---\n" + file_path.read_text(encoding='utf-8', errors='ignore')
                        except Exception:
                            pass
        return ""

    def run_interactive_standup(self, user_intent: str, extracted_source_context: str = ""):
        print("\n🔍 Stage 1: Aligning with documentation mapping...")
        doc_map = self.extract_linked_docs()

        relevant_docs = []
        keywords = user_intent.lower().replace(",", "").replace(".", "").split()
        for key, doc in doc_map.items():
            if any(kw in key or kw in doc["content"].lower() for kw in keywords if len(kw) > 3):
                # Pull first 1500 chars for planning mapping
                relevant_docs.append(f"### Spec: {doc['title']} ({doc['path'].name})\n{doc['content'][:1500]}\n...")

        doc_context_str = "\n\n".join(relevant_docs) if relevant_docs else "No specific matching specifications found."
        active_state = self.active_state_path.read_text(encoding='utf-8', errors='ignore')

        system_prompt = (
            "You are the Architectural Planner for a Space Conquest Game. "
            "Propose the next 3 immediate, micro sequential steps or choices for development based on our specs. Be brief."
        )

        prompt_payload = f"""
[SPEC SUMMARIES]
{doc_context_str}

[CURRENT STATE]
{active_state}

[USER INTENT]
{user_intent}
"""
        # If we already have approved source files in a deeper look, bypass the pitch phase
        if extracted_source_context:
            self.execute_code_generation(user_intent, doc_context_str, extracted_source_context)
            return

        print("🤖 Stage 2: Consulting Codex for structural options...")
        response = self.client.chat.completions.create(
            model="gpt-6-luna",
            reasoning_effort="low", # Low effort for quick, cheap planning
            messages=[
                {"role": "system", "content": system_prompt},
                {"role": "user", "content": prompt_payload}
            ]
        )

        suggestions = self._parse_api_response(response)

        print("\n=================== CODEX ARCHITECTURAL PITCH ===================")
        print(suggestions)
        print("=================================================================\n")

        print("👤 Action Required: Review the proposed path.")
        user_choice = input("Type 'approve' to lock it in, or type additions/pivots: ")

        if user_choice.strip().lower() == 'approve':
            print("\n💾 Task Approved. Updating ACTIVE_STATE.md...")
            new_state = f"# Active Task State\n- **Last Goal:** {user_intent}\n\n## Approved Plan:\n{suggestions}"
            self.active_state_path.write_text(new_state, encoding='utf-8')

            # Step into the contextual implementation loop
            self.execute_code_generation(user_intent, doc_context_str, "")
        else:
            self.run_interactive_standup(f"{user_intent} (Adjustment: {user_choice})")

    def execute_code_generation(self, user_intent: str, doc_context: str, source_context: str):
        print("\n🚀 Phase 2: Commencing code generation loop...")
        print("-----------------------------------------------------------------")

        execution_prompt = f"""
[SPECS]
{doc_context}

[SOURCE CONTEXT PROVIDED]
{source_context if source_context else "None provided yet. If you need existing file context to write complete code, ask for them by exact keyword names."}

[GOAL TO IMPLEMENT]
{user_intent}

CRITICAL INSTRUCTIONS:
- If you have enough context, you MUST output the source code using this EXACT block syntax:
FILEPATH: [relative/path/to/file.ext]
CODE:
```[lang]
[code]
```
- If you are missing API classes or systems and CANNOT write the code safely, you MUST respond by listing the missing components like this:
NEED_CONTEXT: [Keyword1, Keyword2, Keyword3]
"""

        print("🧠 Launching deep reasoning loop (Reasoning: HIGH)...")
        exec_response = self.client.chat.completions.create(
            model="gpt-6-luna",
            reasoning_effort="high", # High effort for code synthesis
            messages=[
                {"role": "system", "content": "You are a precise Senior Developer. Output code structure or state contexts you need. Never use placeholders."},
                {"role": "user", "content": execution_prompt}
            ]
        )

        exec_output = self._parse_api_response(exec_response)

        # Check if the model is asking for file context
        if "NEED_CONTEXT:" in exec_output:
            keywords_raw = re.search(r'NEED_CONTEXT:\s*\[(.*?)\]', exec_output)
            if keywords_raw:
                kws = [k.strip() for k in keywords_raw.group(1).split(",")]
                print(f"🔍 Agent requested local codebase files matching: {kws}")

                accumulated_context = source_context
                for kw in kws:
                    found_src = self.find_file_by_name(kw)
                    if found_src:
                        print(f"📦 Found and injected code file context for: '{kw}'")
                        accumulated_context += "\n\n" + found_src

                # Loop back with the new context files automatically!
                if accumulated_context:
                    self.execute_code_generation(user_intent, doc_context, accumulated_context)
                    return

        # Parse output file
        path_match = re.search(r'FILEPATH:\s*([^\n]+)', exec_output)
        code_match = re.search(r'```[a-zA-Z]*\n(.*?)```', exec_output, re.DOTALL)

        if path_match and code_match:
            target_rel_path = path_match.group(1).strip()
            # Clean any invalid characters or text markers from path parsing
            if "cannot determine" in target_rel_path.lower():
                print("⚠️ Code generated, but file path is missing target identifiers.")
                return

            generated_code = code_match.group(1)
            full_target_path = self.project_root / target_rel_path
            full_target_path.parent.mkdir(parents=True, exist_ok=True)
            full_target_path.write_text(generated_code, encoding='utf-8')
            print(f"\n======== GENERATED SOURCE CODE FOR {target_rel_path} ========")
            print(f"✅ Successfully wrote code directly to: {target_rel_path}")
        else:
            print("\n=================== SYSTEM MESSAGE / RESPONSE ===================")
            print(exec_output)
            print("=================================================================")

    def _parse_api_response(self, response) -> str:
        """Ensures safe parsing regardless of response wrapping layouts."""
        if isinstance(response, list):
            return response[0].message.content if hasattr(response[0], 'message') else str(response)
        elif hasattr(response, 'choices') and len(response.choices) > 0:
            return response.choices[0].message.content
        return str(response)

if __name__ == "__main__":
    PROJECT_DIR = os.path.dirname(os.path.abspath(__file__))
    agent = SpaceConquestController(PROJECT_DIR)

    print("🛸 Welcome to the Space Conquest Controller Agent Terminal")
    initial_input = input("What system are we looking to modify or implement next? \n> ")
    agent.run_interactive_standup(initial_input)

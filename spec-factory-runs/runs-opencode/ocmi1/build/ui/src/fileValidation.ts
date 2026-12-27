import { Parser } from "n3";
import { ref } from "vue";

export const MAX_FILE_SIZE = 5_242_880;

export function useFileValidation() {
  const uploadError = ref("");
  const uploadSuccess = ref("");

  async function validateFile(
    file: File | undefined,
    required = true,
  ): Promise<boolean> {
    uploadError.value = "";
    uploadSuccess.value = "";
    if (!file) {
      if (required) {
        uploadError.value = "Vocabulary file is required.";
      }
      return !required;
    }
    if (file.size > MAX_FILE_SIZE) {
      uploadError.value = "The file is larger than 5 MB.";
      return false;
    }
    try {
      const text = await file.text();
      new Parser({ format: "text/turtle" }).parse(text);
      uploadSuccess.value = "Syntax check passed.";
      return true;
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      const line = /line\s+(\d+)/i.exec(message)?.[1];
      const column = /column\s+(\d+)/i.exec(message)?.[1];
      uploadError.value = `Syntax error${line ? ` on line ${line}` : ""}${column ? `, column ${column}` : ""}. ${message}`;
      return false;
    }
  }

  return { uploadError, uploadSuccess, validateFile };
}

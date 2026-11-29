/**
 * Select a PDF from Files and upload it using PATH's existing authenticated CV API.
 * Shared by the student onboarding and profile screens to keep validation consistent.
 */
import { File } from 'expo-file-system';
import * as DocumentPicker from 'expo-document-picker';
import { Platform } from 'react-native';

import { uploadInternCv, type CvUploadResponse } from '@/lib/api';

const MAX_CV_SIZE_BYTES = 5 * 1024 * 1024;
const PDF_MIME_TYPE = 'application/pdf';

/** Expected, actionable local file-selection failure (not a backend error). */
export class CvSelectionError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'CvSelectionError';
  }
}

/**
 * Android uses Expo FileSystem's native picker so the returned File keeps the
 * Storage Access Framework read permission for the lifetime of the upload.
 */
async function pickAndroidPdf(): Promise<File | null> {
  try {
    const pickerResult = await File.pickFileAsync({
      mimeTypes: [PDF_MIME_TYPE],
      multipleFiles: false,
    });

    if (pickerResult.canceled) {
      return null;
    }

    return pickerResult.result;
  } catch {
    throw new CvSelectionError('Could not open Files. Please try again.');
  }
}

function isPdfSelection(
  fileName: string,
  mimeType?: string | null,
  extension?: string | null,
): boolean {
  const normalizedName = fileName.trim().toLowerCase();
  const normalizedMime = mimeType?.trim().toLowerCase() ?? '';
  const normalizedExtension = extension?.trim().toLowerCase() ?? '';

  // Some Android document providers return a valid PDF with no ".pdf" suffix in
  // the display name. Accept the provider-reported PDF MIME type/extension too.
  // The backend still validates the actual %PDF- signature before storing the CV.
  return (
    normalizedName.endsWith('.pdf') ||
    normalizedMime === PDF_MIME_TYPE ||
    normalizedExtension === '.pdf'
  );
}

/** Returns null if the user cancels without choosing a file. */
export async function pickAndUploadInternCv(token: string): Promise<CvUploadResponse | null> {
  let selectedFile: File;
  let selectedName: string;
  let selectedSize: number | null | undefined;
  let selectedMimeType: string | null | undefined;
  let selectedExtension: string | null | undefined;

  if (Platform.OS === 'android') {
    const androidFile = await pickAndroidPdf();
    if (!androidFile) {
      return null;
    }

    selectedFile = androidFile;
    selectedName = androidFile.name || 'cv.pdf';
    selectedSize = androidFile.size;
    selectedMimeType = androidFile.type;
    selectedExtension = androidFile.extension;
  } else {
    // Keep the already-working iOS flow unchanged.
    let result: DocumentPicker.DocumentPickerResult;
    try {
      result = await DocumentPicker.getDocumentAsync({
        type: PDF_MIME_TYPE,
        multiple: false,
        copyToCacheDirectory: true,
      });
    } catch {
      throw new CvSelectionError('Could not open Files. Please try again.');
    }

    if (result.canceled || !result.assets?.length) {
      return null;
    }

    const asset = result.assets[0];
    selectedFile = new File(asset.uri);
    selectedName = asset.name;
    selectedSize = asset.size;
    selectedMimeType = asset.mimeType;
    selectedExtension = selectedName.toLowerCase().endsWith('.pdf') ? '.pdf' : undefined;
  }

  if (!isPdfSelection(selectedName, selectedMimeType, selectedExtension)) {
    throw new CvSelectionError('Please select a PDF document.');
  }

  if (typeof selectedSize === 'number' && selectedSize > MAX_CV_SIZE_BYTES) {
    throw new CvSelectionError('Your CV must be 5 MB or smaller.');
  }

  // Use application/pdf explicitly for the multipart request. The backend also validates
  // the actual PDF signature, so MIME metadata alone is never trusted as the final check.
  return uploadInternCv(token, {
    source: selectedFile,
    name: selectedName,
    mimeType: PDF_MIME_TYPE,
  });
}

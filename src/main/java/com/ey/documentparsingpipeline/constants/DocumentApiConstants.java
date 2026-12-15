package com.ey.documentparsingpipeline.constants;

import java.util.List;

public final class DocumentApiConstants {
    public static final String PDF_EXTENSION = ".pdf";
    public static final String PNG_EXTENSION = ".png";
    public static final String JPG_EXTENSION = ".jpg";
    public static final String JPEG_EXTENSION = ".jpeg";
    public static final String DOCX_EXTENSION = ".docx";
    public static final String CSV_EXTENSION = ".csv";
    public static final String XLSX_EXTENSION = ".xlsx";
    public static final String XLS_EXTENSION = ".xls";
    public static final String JSON_EXTENSION = ".json";
    public static final String TXT_EXTENSION = ".txt";

    public static final List<String> SUPPORTED_FILE_EXTENSIONS = List.of(
            PDF_EXTENSION, PNG_EXTENSION, JPG_EXTENSION, JPEG_EXTENSION, DOCX_EXTENSION,
            CSV_EXTENSION, XLSX_EXTENSION, XLS_EXTENSION, JSON_EXTENSION, TXT_EXTENSION
    );

    public static final int HTTP_STATUS_FORBIDDEN = 403;
    public static final int HTTP_STATUS_PAYLOAD_TOO_LARGE = 413;

    private DocumentApiConstants() {
    }
}

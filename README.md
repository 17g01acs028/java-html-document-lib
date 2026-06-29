# PDF Template Studio

The HTML Template Studio is the main application at `/`. It creates reusable document templates with text variables, image variables, shapes, backgrounds, and API PDF generation.

## Run Locally

```bash
mvn spring-boot:run
```

Open `http://localhost:8085/`.

- API documentation: `http://localhost:8085/api-docs.html`
- Legacy PDF/AcroField editor: `http://localhost:8085/legacy-pdf-editor.html`

## Docker

```bash
docker build -t pdf-template-studio .
docker run --rm -p 8085:8085 \
  -v pdf-template-data:/app/data \
  pdf-template-studio
```

## Hosting Variables

| Variable | Default | Purpose |
| --- | --- | --- |
| `PORT` | `8085` | Hosting platform HTTP port |
| `APP_DATA_DIR` | `data` | Persistent directory containing SQLite |
| `CORS_ALLOWED_ORIGINS` | `*` | Comma-separated browser client origins |

Mount `APP_DATA_DIR` on persistent storage. Without a persistent volume, saved templates will be lost when a container is replaced.

## Generate A PDF

Generate from a saved template:

```bash
curl -X POST "https://your-host/api/html-templates/TEMPLATE_ID/generate" \
  -H "Content-Type: application/json" \
  -o document.pdf \
  -d '{"values":{"customer_name":"Defence SACCO"}}'
```

Alternatively, submit complete exported template JSON to:

```http
POST /api/html-certificates/generate
Content-Type: application/json
Accept: application/pdf
```
# java-html-document-lib

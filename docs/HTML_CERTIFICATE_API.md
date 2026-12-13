# HTML Certificate Template API

This API is separate from the older PDF editor/filler flow. Use it for templates built in `certificate-html.html`.

## Saved Templates

The editor saves HTML templates in `data/pdf_templates.sqlite`.

- `GET /api/html-templates` lists saved templates.
- `POST /api/html-templates` creates a template from `{ "name": "...", "template": { ... } }`.
- `GET /api/html-templates/{id}` returns a complete template.
- `PUT /api/html-templates/{id}` updates it.
- `DELETE /api/html-templates/{id}` deletes it.
- `POST /api/html-templates/{id}/generate` generates a PDF using `{ "values": { ... } }`.

After the first manual save, editor changes are automatically saved to the same template.

## Editor Workflow

1. Open `http://localhost:8085/certificate-html.html`.
2. Upload a clean background image or PDF background.
3. Add text, lines, rectangles, circles, triangles, images, or image placeholders.
4. Use variables like `{{customer_name}}` in text.
5. Use image placeholders when the image will be supplied later by API, for example `company_logo`.
6. Export `Template JSON`.

The exported JSON is arranged for API clients:

- `variables` and `values` are at the top so clients can see what to provide.
- `size.width` and `size.height` define the document aspect ratio.
- `pages[].items` contains the editor layout.
- `assets` is at the bottom because backgrounds and images can contain large base64 strings.

## Generate From Template JSON

Endpoint:

```http
POST /api/html-certificates/generate
Content-Type: application/json
Accept: application/pdf
```

Minimal payload shape:

```json
{
  "version": 1,
  "name": "commissioning-certificate",
  "variables": {
    "customer_name": {
      "type": "text",
      "label": "Customer Name",
      "required": false
    },
    "vendor_name": {
      "type": "text",
      "label": "Vendor Name",
      "required": false
    },
    "company_logo": {
      "type": "image",
      "label": "Company Logo",
      "required": false
    }
  },
  "values": {
    "customer_name": "Defence SACCO",
    "vendor_name": "Sky World Limited",
    "company_logo": "https://example.com/logo.png"
  },
  "pages": [
    {
      "name": "Page 1",
      "background": "page_1_background",
      "items": [
        {
          "id": "item_1",
          "type": "text",
          "text": "system implemented for <strong>{{customer_name}}</strong> by <strong>{{vendor_name}}</strong>",
          "box": {
            "x": 0.25,
            "y": 0.52,
            "w": 0.5,
            "h": 0.14
          },
          "style": {
            "font": "Inter",
            "size": 17,
            "line": 1.16,
            "color": "#111827",
            "fill": "transparent",
            "align": "center",
            "valign": "middle",
            "outline": false
          }
        },
        {
          "id": "item_2",
          "type": "image-placeholder",
          "variable": "company_logo",
          "fit": "contain",
          "box": {
            "x": 0.08,
            "y": 0.08,
            "w": 0.14,
            "h": 0.16
          },
          "style": {
            "outline": false
          }
        }
      ]
    }
  ],
  "assets": {
    "backgrounds": {
      "page_1_background": "data:image/png;base64,..."
    },
    "images": {}
  }
}
```

Coordinates are normalized percentages from `0` to `1`, relative to the page.

Image values can be any of these:

- `https://example.com/logo.png`
- `data:image/png;base64,...`
- raw base64 image data

The older internal shape with `pages[].elements`, `kind`, `template`, `x`, `y`, `width`, and `height` is still accepted for backward compatibility.

Supported item `type` values are `text`, `rectangle`, `line`, `ellipse`, `triangle`, `image`, and `image-placeholder`. Shape styling supports `fill`, optional outlines, `rotation`, and `opacity`.

## Multi-Page Statements

For statements or reports, send multiple pages:

```json
{
  "values": {
    "account_name": "Jane Doe"
  },
  "pages": [
    {
      "name": "Cover",
      "background": "first_page",
      "items": []
    },
    {
      "name": "Statement Page",
      "background": "other_pages",
      "items": []
    }
  ],
  "assets": {
    "backgrounds": {
      "first_page": "data:image/png;base64,...",
      "other_pages": "data:image/png;base64,..."
    },
    "images": {}
  }
}
```

Use one background for the first page and another for continuation pages.

## Exact Browser Render PDF

The editor's `Generate API PDF` button uses:

```http
POST /api/html-certificates/rendered-pdf
```

This endpoint accepts a rendered PNG data URL and wraps it into a PDF. It matches what the browser preview shows.

## Error Responses

Errors return JSON:

```json
{
  "code": "BAD_TEMPLATE_REQUEST",
  "message": "No template elements found.",
  "solution": "Compare your payload with docs/HTML_CERTIFICATE_API.md..."
}
```

Common fixes:

- Ensure `Content-Type: application/json`.
- Ensure `pages[].items` exists for multi-page payloads.
- Ensure image values are reachable URLs, raw base64, or valid data URLs such as `data:image/png;base64,...`.
- For `image-placeholder`, provide the image in `values` using the same key as `variable`.

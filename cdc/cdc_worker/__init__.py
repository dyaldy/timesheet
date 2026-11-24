"""Change Data Capture worker: PostgreSQL timesheets -> MongoDB projection.

PRD section 8 (optional phase). PostgreSQL stays the source of truth; this
worker mirrors committed timesheet changes into the MongoDB
``timesheet_projection`` collection so the report endpoint can be pointed at
MongoDB (``REPORT_SOURCE=mongo``) and produce the same result as PostgreSQL.

Run it as ``python -m cdc_worker`` from the ``cdc`` directory. See the
"Change Data Capture (CDC)" section of the repository README.
"""

__all__ = ["__version__"]

__version__ = "1.0.0"

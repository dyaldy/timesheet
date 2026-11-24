"""Command-line entry point: ``python -m cdc_worker`` (run it from ``cdc/``).

Modes
-----
(default)   snapshot if needed, then follow committed changes until Ctrl-C
--once      snapshot if needed, then apply everything currently available and exit
--reset     drop the slot, empty the projection and the checkpoint, then run
--status    print the recorded progress and the projection size, then exit

``--reset`` and ``--once`` together are how the lab starts from a clean slate;
``--once`` alone is what the AT-06..AT-09 runs use to apply a known set of
changes deterministically.
"""

from __future__ import annotations

import argparse
import logging
import sys

from . import __version__
from .checkpoint import CheckpointStore
from .config import Config
from .pipeline import CdcPipeline
from .projection import ProjectionWriter
from .source import PostgresSource


def _parse_args(argv: list[str] | None) -> argparse.Namespace:
	parser = argparse.ArgumentParser(
		prog="cdc_worker",
		description="Mirror timesheet changes from PostgreSQL into the MongoDB timesheet_projection "
			"collection (PRD section 8).",
	)
	parser.add_argument("--once", action="store_true",
		help="apply everything available now and exit instead of polling")
	parser.add_argument("--reset", action="store_true",
		help="drop the replication slot and empty the projection before starting")
	parser.add_argument("--status", action="store_true",
		help="print the recorded checkpoint and projection size, then exit")
	parser.add_argument("-v", "--verbose", action="store_true", help="log every applied change")
	parser.add_argument("--version", action="version", version=f"cdc_worker {__version__}")
	return parser.parse_args(argv)


def _configure_logging(verbose: bool) -> None:
	logging.basicConfig(
		level=logging.DEBUG if verbose else logging.INFO,
		format="%(asctime)s %(levelname)-7s %(message)s",
		datefmt="%Y-%m-%dT%H:%M:%S",
		stream=sys.stdout,
		force=True,
	)
	# The driver loggers print every command when the root level is DEBUG, which
	# buries the worker's own lines. Their warnings and errors still show.
	for noisy in ("pymongo", "psycopg"):
		logging.getLogger(noisy).setLevel(logging.WARNING)


def _print_status(config: Config, writer: ProjectionWriter, checkpoint: CheckpointStore) -> int:
	document = checkpoint.load()
	writer.ping()
	print(f"projection : {config.mongo_database}.{config.projection_collection} "
		f"-> {writer.count()} document(s)")
	if document is None:
		print("checkpoint : (none recorded)")
		return 0
	for key in sorted(document):
		if key != "_id":
			print(f"  {key:<14}: {document[key]}")
	return 0


def main(argv: list[str] | None = None) -> int:
	args = _parse_args(argv)
	_configure_logging(args.verbose)
	logger = logging.getLogger("cdc_worker")

	config = Config.from_env()
	source = PostgresSource(config)
	writer = ProjectionWriter(config)
	checkpoint = CheckpointStore(config)
	pipeline = CdcPipeline(config, source, writer, checkpoint, logger)

	try:
		if args.status:
			logger.info("target %s", config.describe())
			return _print_status(config, writer, checkpoint)

		logger.info("cdc worker %s starting; target %s", __version__, config.describe())
		if args.reset:
			pipeline.reset()
		pipeline.prepare()
		if args.once:
			pipeline.run_once()
		else:
			pipeline.run_forever()
		return 0
	except KeyboardInterrupt:
		logger.info("stopped by user")
		return 130
	except Exception as error:  # noqa: BLE001 - top-level guard: report, then exit non-zero
		# The message is a driver/server message. Config.describe() never
		# contains a password, so nothing sensitive reaches the console
		# (FR-CDC-04).
		logger.error("cdc worker failed: %s: %s", type(error).__name__, error)
		return 1
	finally:
		pipeline.close()


if __name__ == "__main__":
	raise SystemExit(main())

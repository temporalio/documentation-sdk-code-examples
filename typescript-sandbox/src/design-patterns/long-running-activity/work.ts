// Stand-ins for the work the long-running Activities do. Tests replace them
// to record what was processed, make items fail, or request cancellation.
let lineHandler: (line: string) => void = () => {};
let itemHandler: (itemId: string) => Promise<void> = async () => {};
let cleanupHandler: () => void = () => {};

export function processLine(line: string): void {
  lineHandler(line);
}

export function processItem(itemId: string): Promise<void> {
  return itemHandler(itemId);
}

export function cleanupResources(): void {
  cleanupHandler();
}

export function setHandlers(handlers: {
  processLine?: (line: string) => void;
  processItem?: (itemId: string) => Promise<void>;
  cleanupResources?: () => void;
}): void {
  lineHandler = handlers.processLine ?? (() => {});
  itemHandler = handlers.processItem ?? (async () => {});
  cleanupHandler = handlers.cleanupResources ?? (() => {});
}

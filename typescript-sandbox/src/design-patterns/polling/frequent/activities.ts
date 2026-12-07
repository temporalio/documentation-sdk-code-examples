// @@@SNIPSTART typescript-pattern-polling-frequent-activity
import { heartbeat, sleep } from '@temporalio/activity';
import { externalService } from '../external-service';

export async function doPoll(): Promise<string> {
  while (true) {
    heartbeat();

    const result = await externalService.checkStatus();

    if (result === 'COMPLETED') {
      return result;
    }

    await sleep('1s');
  }
}
// @@@SNIPEND

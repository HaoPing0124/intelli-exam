"""隔离回归用的固定模型输出。只在本机监听，不持有业务权限，不连接外部模型，不记录输入。"""
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import time


def propose(data):
    text = data['text']
    if '延迟样例' in text:
        time.sleep(2)
    actions = data['actions']
    if '伪造样例' in text:
        return {'actions': actions, 'actorId': '1'}
    if '错名样例' in text:
        actions[0]['arguments']['name'] = '模型擅自更改名称'
    if '拒绝样例' in text:
        return {'actions': []}
    return {'actions': actions}


def suggest(data):
    assert set(data) == {'stem', 'reference', 'rubric', 'answer'}
    answer = data['answer']
    # 特定合成输入用于模拟跨请求的延迟或证据与作答不匹配。
    if '延迟样例' in answer:
        time.sleep(2)
    quote = '参考原文' if answer == '无效引文样例' else answer[:100]
    if '对象是' in answer:
        quote = answer[answer.index('对象是'):]
    start = len(answer[:max(0, answer.find(quote))].encode('utf-16-le')) // 2
    end = start + len(quote.encode('utf-16-le')) // 2
    items = []
    for i, rule in enumerate(data['rubric'], 1):
        assert rule['id'] == 'k' + str(i)
        items.append(dict(id=rule['id'], hit=True, start=start, end=end, quote=quote,
                          score=rule['points'], deduction=0, reason='原文包含评分点的关键表述。',
                          suggestion='请核对这段表述和参考答案的含义是否一致。', review=False))
    return dict(total=round(sum(x['score'] for x in items), 2), confidence=0.86, items=items)


class Fixture(BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'

    def log_message(self, *_):
        pass

    def log_request(self, code='-', size='-'):
        print('fixture HTTP', code, flush=True)

    def do_POST(self):
        try:
            size = int(self.headers.get('Content-Length', '0'))
            if self.path != '/v1/chat/completions' or not 0 < size <= 512_000:
                return self.send_error(400)
            body = json.loads(self.rfile.read(size))
            assert body['model'] == 'exam-fixture-v1'
            msg = {m['role']: m['content'] for m in body['messages']}
            data = json.loads(msg['user'])
            if 'RUBRIC_ADVICE' in msg['system']:
                output = suggest(data)
            elif {'text', 'actions'} <= data.keys():
                output = propose(data)
            else:
                return self.send_error(400)
        except (KeyError, TypeError, AssertionError, ValueError, IndexError) as failure:
            print(type(failure).__name__, flush=True)
            return self.send_error(422)
        value = {
            'model': body['model'], 'id': 'chatcmpl-fixture', 'object': 'chat.completion',
            'created': int(time.time()),
            'choices': [dict(index=0, finish_reason='stop', message=dict(
                role='assistant', content=json.dumps(output, ensure_ascii=False)))],
            'usage': dict(prompt_tokens=40, completion_tokens=60, total_tokens=100),
        }
        raw = json.dumps(value).encode()
        self.send_response(200)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(raw)))
        self.end_headers()
        self.wfile.write(raw)


if __name__ == '__main__':
    ThreadingHTTPServer(('127.0.0.1', 18914), Fixture).serve_forever()

import time
from datetime import datetime, timezone, timedelta
from school import school, add_question, question
from test_papers import publish_paper


def stamp(seconds):
    return (datetime.now(timezone.utc)+timedelta(seconds=seconds)).isoformat(timespec='milliseconds')


def wait_until(value, margin=0.05):
    seconds = datetime.fromisoformat(value).timestamp() - time.time()
    if seconds > 60:
        raise ValueError("测试场次等待过长")
    time.sleep(max(0, seconds+margin))


def plan(course, paper, room, **changes):
    data = dict(courseId=course, paperVersionId=paper["versionId"], title="期末测验",classIds=[room],
                startsAt=stamp(600),endsAt=stamp(6000),minutes=90,passScore=0,
                shuffleOptions=True,shuffleQuestions=True,switchPolicy="WARN",instructions="独立作答")
    return {**data,**changes}


def publish(t, data):
    row = t.post("/exams", data)
    return t.post("/exams/"+row["id"]+"/publish", {"policyVersion":row["policyVersion"]})


def example(tag, count=1, kinds=("SINGLE","MULTIPLE","TRUE_FALSE","SHORT")):
    admin,t,course,bank,room,students=school(tag,count)
    items = [add_question(t,question(bank,k,2,k)) for k in kinds]
    p = publish_paper(t,course,*[(x,2) for x in items])
    return admin,t,course,bank,room,students,p

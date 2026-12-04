package app.mnemo.data.seed

/**
 * Content of the "Polite English" deck ([PoliteEnglishDeck]). One card per line, fields separated by `|`:
 * situation | natural & polite | to avoid (or -) | more formal / professional (or -) | when and why
 */
internal object PoliteEnglishContent {
    const val POLITE = """
Someone holds the door open for you.|Thanks so much!|-|Thank you, that's very kind.|Small favours get a quick, warm thanks. "Cheers" is fine with friends in the UK.
A colleague helped you a lot with a project.|I really appreciate your help with this.|Thanks.|I'm very grateful for all your support.|For bigger help, say what you're thankful for. A bare "thanks" can sound cold.
Someone thanks you for a small favour.|No problem! / You're welcome.|-|My pleasure.|"No worries" is casual. "My pleasure" sounds warm and is good with customers.
Someone thanks you for a big favour.|I'm glad I could help.|No problem.|It was my pleasure. Let me know if you need anything else.|For big favours, show you were happy to help, not that it was "nothing".
You need to pass someone in a narrow space.|Excuse me, sorry.|Move.|-|"Excuse me" asks for space. Adding "sorry" makes it softer in British English.
You want a stranger's attention to ask something.|Excuse me, could I ask you something?|Hey! / Hello, you!|Excuse me, sorry to bother you.|Start with "Excuse me" before any question to a stranger.
You bump into someone by accident.|Oh, sorry!|-|I do apologise.|Quick accidents need a quick "sorry". "I apologise" sounds too formal here.
You didn't hear what someone said.|Sorry? / Sorry, what was that?|What?|I'm sorry, could you repeat that?|"What?" sounds rude. "Pardon?" is polite but a bit old-fashioned.
You accept an offer of coffee.|Yes, please. That would be lovely.|Yes.|That would be great, thank you.|Always add "please" when you accept. A bare "yes" sounds abrupt.
You refuse an offer of food.|No, thanks. I'm fine.|No.|That's very kind, but I'll pass, thank you.|Add "thanks" to a "no". You can give a short reason if you want: "I've just eaten."
You want to interrupt someone politely.|Sorry to interrupt, but…|Wait, listen.|Excuse me for interrupting, but…|Say sorry first, then make your point short.
Someone gives you a compliment.|Thank you! That's nice of you to say.|No, it's not good.|Thank you, I appreciate that.|Accept compliments with thanks. Rejecting them can sound awkward.
You want to leave a group for a moment.|Excuse me for a moment.|I go now.|Would you excuse me for a moment?|Use this before you leave a table, a meeting or a conversation.
Someone sneezes.|Bless you!|-|-|This is the normal, friendly reply in English-speaking countries.
You enter someone's office.|Sorry to bother you — do you have a minute?|I need you.|Is now a good time?|Check that they're free before you start talking.
You want to thank someone for their time.|Thanks for your time.|-|Thank you for taking the time to meet with me.|Good at the end of a meeting, a call or an interview.
You thank someone in advance in an email.|Thanks in advance for your help.|You must help me.|I'd appreciate your help with this.|"Thanks in advance" is common but can feel pushy. "I'd appreciate…" is softer.
You receive a gift.|Oh, thank you! You shouldn't have!|-|Thank you so much, this is very thoughtful.|"You shouldn't have" is a polite, happy reaction, not a complaint.
Someone offers to help and you don't need it.|That's kind of you, but I'm fine, thanks.|No, I don't need you.|Thanks for offering, but I've got it covered.|Thank them for the offer even when you say no.
You want to say thanks to a group.|Thanks, everyone!|-|I'd like to thank you all for…|In speeches and emails, "I'd like to thank…" sounds professional.
Someone lets you go first.|Oh, thank you!|-|After you. / Thank you, that's kind.|If you want them to go first, say "After you" or "Go ahead".
You ask someone to wait.|Just a moment, please.|Wait.|Would you mind waiting a moment?|"Wait" alone is a command. Add "just a moment" or "please".
Someone apologises for something small.|Don't worry about it!|-|That's quite all right.|Show it's not a problem. "No worries" is very common and friendly.
You want to say goodbye after help in a shop.|Thanks for your help. Have a nice day!|-|-|A thank-you plus a good wish is the usual friendly ending.
"""

    const val REQUESTS = """
You want a friend to pass the salt.|Could you pass the salt, please?|Give me the salt.|-|"Could you…, please?" is the safest polite request for everyday things.
You need help from a colleague.|Could you give me a hand with this?|Help me.|Would you be able to help me with this?|"Give me a hand" is friendly. "Would you be able to…" is more formal.
You want to borrow a pen.|Can I borrow your pen for a second?|Give me your pen.|Would you mind if I borrowed your pen?|"Can I…?" is fine with friends. "Would you mind if I…?" is extra polite.
You ask a big favour.|I hate to ask, but could you possibly…?|You need to do this for me.|I was wondering if you could possibly…|For big favours, show you know it's a lot to ask.
You want a document by Friday.|Could you send it to me by Friday?|Send it by Friday.|Would it be possible to have it by Friday?|A deadline still needs a question form to sound polite.
You order coffee in a café.|Could I have a latte, please?|I want a latte.|I'd like a latte, please.|"I want" sounds childish or rude. "Could I have…" or "I'd like…" are normal.
You want someone to speak more slowly.|Could you speak a bit more slowly, please?|Speak slowly.|Would you mind speaking a little more slowly?|"A bit" and "a little" make a request softer.
You want someone to close the window.|Would you mind closing the window?|Close the window.|-|After "Would you mind", use the -ing form. Answer "No, not at all" to say yes.
You ask for directions.|Excuse me, could you tell me how to get to the station?|Where is the station?|-|Indirect questions ("Could you tell me…?") sound more polite to strangers.
You want to change a meeting time.|Would it be OK to move our meeting to 3?|Change the meeting to 3.|Would it be possible to reschedule for 3 pm?|Ask; don't announce. It lets the other person agree.
You want someone to check your work.|Could you take a quick look at this when you have a moment?|Check this.|When you have a moment, could you review this?|"When you have a moment" shows respect for their time.
You need something urgently.|Sorry to rush you, but could I have this today?|I need this now.|I'm afraid this is quite urgent — could you prioritise it?|Explain the urgency and apologise for the pressure.
You ask for a discount.|Is there any chance of a discount?|Give me a discount.|Is there any flexibility on the price?|"Is there any chance…" is a light, polite way to ask for something unlikely.
You ask someone to turn down music.|Sorry, would you mind turning the music down a bit?|Turn it down.|-|Start with "sorry" to soften a complaint.
You ask for a favour by email.|I was wondering if you could help me with something.|I need you to help me.|I'd be grateful if you could…|"I was wondering if…" is very polite and common in emails.
You want to ask for a lift home.|Would you mind giving me a lift home?|Drive me home.|-|Use "would you mind" when the favour costs them time or effort.
You want to join someone's table.|Is this seat free?|I sit here.|Do you mind if I sit here?|Ask before you sit. "Is anyone sitting here?" also works.
You need someone to repeat a number.|Sorry, could you say that number again?|Again.|Could you repeat that number, please?|"Sorry" + "could you" is quick and polite.
You ask a waiter for the bill.|Could we have the bill, please?|Bill!|Could we get the check, please? (US)|Make eye contact or raise a hand a little. Don't shout or snap fingers.
You ask a stranger to take a photo.|Excuse me, would you mind taking a photo of us?|Take our photo.|-|Thank them after: "Thanks so much!"
You want to ask for someone's opinion.|What do you think about this?|-|I'd value your opinion on this.|Asking for opinions makes people feel respected.
You want to ask for more time.|Would it be OK if I sent it tomorrow instead?|I can't do it today.|Would it be possible to have an extra day?|Offer a new time instead of only saying no.
You accept someone's request.|Sure, no problem!|OK.|Of course, I'd be happy to.|"Sure" and "Of course" sound willing. A flat "OK" can sound reluctant.
You refuse a request politely.|I'm sorry, I'm afraid I can't this time.|No.|Unfortunately, I won't be able to.|"I'm afraid" softens bad news. You can offer another option.
"""

    const val CONVERSATION = """
You meet a friend in the morning.|Hi! How are you doing?|Hello. What is your condition?|Good morning. How are you?|"How are you?" is a greeting, not a real question. Answer short.
Someone asks "How are you?"|I'm good, thanks. And you?|I am fine. (and stop)|Very well, thank you. And yourself?|Always ask back: "And you?" — otherwise it sounds cold.
You meet someone new.|Nice to meet you. I'm Ana.|My name is Ana. (only)|It's a pleasure to meet you.|Say your name and "nice to meet you". Shake hands in formal settings.
You end a first meeting.|It was lovely to meet you.|Bye.|It was a pleasure meeting you.|Use "meet" at the start and "meeting/to meet you" at the end.
You see a neighbour you know a little.|Morning! Lovely day, isn't it?|-|-|The weather is the safest small talk. Short and friendly is enough.
You want to start small talk at a party.|So, how do you know Sam?|What is your job and age?|-|Ask about the shared connection. Avoid age, money, weight and religion.
You ask about someone's weekend.|Did you do anything nice at the weekend?|What did you do?|How was your weekend?|"Anything nice" sounds friendly and easy to answer.
Someone asks about your weekend.|It was nice, thanks — pretty relaxing. How about yours?|Good.|-|Give a little detail and ask back to keep the talk going.
You want to introduce two people.|Ana, this is Tom. Tom works with me.|-|Ana, I'd like you to meet Tom.|Add one detail about each person to help them start talking.
You forgot someone's name.|I'm so sorry, I've forgotten your name.|What's your name again? (blunt)|Sorry, could you remind me of your name?|It happens to everyone. Saying sorry makes it fine.
You want to end a conversation politely.|Anyway, I should get going. It was great to see you!|I go now. Bye.|I'm afraid I need to head off. Lovely talking to you.|Use "anyway" as a signal, give a reason, then a warm goodbye.
You want to leave a party.|I'm going to head off. Thanks for having me!|I leave.|Thank you for a lovely evening.|Thank the host before you leave.
You see an old friend after a long time.|Long time no see! How have you been?|-|It's been ages! How are things?|"How have you been?" asks about the whole time since you met.
Someone says they are busy.|Sounds like a busy week! Hope it calms down soon.|OK.|-|Show interest or sympathy with a short comment.
Someone shares good news.|That's fantastic! Congratulations!|OK, good.|Congratulations, that's wonderful news.|Show real excitement. A flat "good" sounds uninterested.
Someone shares bad news.|Oh no, I'm so sorry to hear that.|That's bad.|I'm very sorry to hear that.|Show sympathy first. Don't jump straight to advice.
You want to keep a conversation going.|Oh really? How did that happen?|OK.|-|Short follow-up questions show you're listening.
You meet a colleague in the lift.|Hi! Busy day?|-|-|A quick question is enough. You don't need a long talk.
You want to say goodbye to a colleague on Friday.|Have a good weekend!|-|Enjoy your weekend.|Reply "You too!" if they say it first.
You leave a friend after coffee.|Great catching up! Let's do this again soon.|Bye.|-|"Catch up" means talk about news since you last met.
You introduce yourself at work.|Hi, I'm Ana — I've just joined the design team.|I am Ana. I am new.|Hello, I'm Ana. I've recently joined as a designer.|Say your name, your team or role, and smile.
Someone asks "What do you do?"|I work in marketing — I look after social media.|I am marketing.|I'm a marketing specialist at…|They mean your job. Give the field and one simple detail.
Someone says "See you later".|See you!|-|-|"See you later" is often just goodbye, even if you won't meet again today.
You call a friend on the phone.|Hi, it's Ana! Is now a good time?|-|Hello, it's Ana here. Do you have a moment?|Say who you are and check they can talk.
"""

    const val OPINIONS = """
You want to share your opinion.|I think we should wait.|We must wait.|In my opinion, it would be better to wait.|"I think" makes it clear it's your view, not a fact.
You want to give a gentle opinion.|I'm not sure, but maybe we could try another way?|Your way is wrong.|Perhaps we could consider another approach?|"Maybe", "perhaps" and questions soften your opinion.
You agree completely.|Absolutely! / I totally agree.|-|I completely agree with you.|Strong agreement words: absolutely, exactly, definitely.
You agree partly.|I see what you mean, but…|-|I agree up to a point, but…|Show you understood before you add your different view.
You disagree politely.|I'm not sure I agree. What about…?|You're wrong.|I see your point, but I have a different view.|Never say "You're wrong". Talk about the idea, not the person.
You strongly disagree in a meeting.|I'm afraid I can't agree with that.|That's a bad idea.|With respect, I see it differently.|"I'm afraid" and "with respect" keep strong disagreement polite.
You disagree with a friend about a film.|Really? I didn't love it, to be honest.|That film was stupid.|-|"To be honest" warns that your opinion is different. Keep it about you.
You want to ask someone's opinion.|What's your take on this?|-|What are your thoughts on this?|"Take" is casual. "Thoughts" works everywhere.
You are not sure what you think.|I'm not sure yet. I need to think about it.|I don't know.|I'd like a bit more time to consider it.|This sounds thoughtful, not unsure or lazy.
You want to say something is a bad idea.|I'm not sure that's the best idea.|That's a terrible idea.|I have some concerns about this.|Understatement ("not the best") is very common in polite English.
You want to criticise work kindly.|This is a good start. Maybe we could make the intro shorter?|The intro is bad.|Overall it's strong. One thing to consider is…|Say something positive first, then give a clear suggestion.
You want to say you prefer something.|I'd rather go on Saturday, if that's OK.|I want Saturday.|I'd prefer Saturday, if possible.|"I'd rather" and "I'd prefer" are softer than "I want".
You want to challenge an idea.|That's interesting — have we thought about the cost?|That won't work.|Could we look at the budget side of this?|A question challenges an idea without attacking it.
You want to agree with a small doubt.|That makes sense, although I'm a bit worried about time.|-|That's a fair point. My only concern is timing.|"Although" or "my only concern" adds a doubt politely.
You want to show you understand another view.|I can see why you'd think that.|-|I understand where you're coming from.|Say this before you disagree. People listen more.
You change your mind.|Actually, you're right. I hadn't thought of that.|-|That's a good point — I've changed my mind.|Admitting it sounds confident, not weak.
Someone says something you think is false.|Are you sure? I read that it's the opposite.|That's not true.|I may be wrong, but I understood it differently.|"I may be wrong, but…" keeps the talk friendly.
You want to give a recommendation.|If I were you, I'd talk to her first.|Talk to her.|It might be worth talking to her first.|"If I were you" and "it might be worth" give advice gently.
You want to stay neutral.|I can see both sides, really.|-|There are good arguments on both sides.|Useful when you don't want to take a side.
You are asked if you like someone's idea and you don't.|It's an interesting idea. Could we look at a few other options too?|I don't like it.|-|"Interesting" + suggestion is a soft way to say no.
You want to make your point stronger.|I really believe this would help.|-|I'm convinced this is the right approach.|Use "really believe" or "convinced" for confidence without aggression.
You want to end a disagreement nicely.|Let's agree to disagree.|-|We may have to agree to disagree on this one.|Use this to finish an argument in a friendly way.
"""

    const val PROFESSIONAL = """
You start a meeting.|Shall we get started?|Start now.|Thanks for coming, everyone. Let's begin.|"Shall we…?" invites people instead of ordering them.
You want to add a point in a meeting.|Could I just add something here?|Stop, I want to talk.|If I may, I'd like to add a point.|Ask before you speak when someone else is talking.
You didn't finish a task on time.|Sorry, I'm running a bit behind on this.|It's not done.|Apologies for the delay — I'll have it to you by Thursday.|Admit it, then give a new date.
You need a colleague to do something.|Could you take care of the slides?|Do the slides.|Would you be able to prepare the slides?|Requests at work should still be questions.
You want to follow up on an email with no reply.|Just following up on my email from Monday.|Why didn't you reply?|I wanted to follow up on my previous message.|"Just following up" is polite and doesn't blame.
You start a work email to someone you know.|Hi Tom, hope you're well.|Tom,|Dear Tom, I hope this email finds you well.|"Hope you're well" is a friendly, common opening.
You end a work email.|Let me know if you have any questions. Best, Ana|-|Please don't hesitate to contact me. Kind regards, Ana|"Best" and "Kind regards" are safe sign-offs.
You attach a file in an email.|Please find the report attached.|Here.|I've attached the report for your review.|"I've attached…" sounds more modern than "Please find attached".
You need to say no to extra work.|I'd love to help, but I'm fully booked this week.|No, I'm busy.|Unfortunately I don't have the capacity right now.|Show willingness, then give a reason.
You want someone's feedback.|I'd love your feedback on this.|Tell me what's wrong.|I'd appreciate any feedback you have.|Invites honest comments in a positive way.
You disagree with your manager.|I see your point. Could I suggest another option?|You're wrong.|I understand the reasoning, but I have a concern.|Respect the person and offer a solution, not just a no.
You want to end a meeting.|I think that's everything. Thanks, everyone!|We're done.|Let's wrap up here. Thanks for your time.|"Wrap up" means finish. Thank people for their time.
You didn't understand a task.|Just to check — do you want the full report or a summary?|I don't understand.|Could you clarify what you need exactly?|Asking to check shows care, not weakness.
You need to delegate a task.|Would you be able to take this on?|You do this.|Could I ask you to handle this?|"Take on" = accept a task or responsibility.
You need to give bad news to a client.|I'm afraid there's been a delay.|It's late.|Unfortunately, we've experienced a delay.|"I'm afraid" and "unfortunately" prepare the listener.
You want to suggest an idea.|What if we tried a shorter version?|Do it shorter.|Might I suggest a shorter version?|"What if we…?" sounds open and collaborative.
You are late for a meeting.|Sorry I'm late — thanks for waiting.|-|Apologies for the delay.|Say sorry briefly. Don't give a long story.
You need to leave a meeting early.|Sorry, I need to leave at 3 — I have another call.|I go at 3.|I'll need to leave a little early, I'm afraid.|Say it at the start of the meeting, not when you stand up.
You want to keep the meeting on topic.|Maybe we can come back to that later?|That's off topic.|Let's park that for now and come back to it.|"Park it" = put it aside for later.
You want a quick call with a colleague.|Do you have five minutes for a quick call?|Call me.|Would you be free for a brief call today?|Say how long it will take.
You thank a colleague in public.|Big thanks to Maria for all her hard work.|-|I'd like to thank Maria for her excellent work.|Public thanks motivates people. Be specific.
You ask for a deadline extension.|Would it be OK to have until Monday?|I can't finish.|Would it be possible to extend the deadline to Monday?|Ask early and suggest a new date.
You chase a colleague for a task.|Just checking in on the report — how's it going?|Where is the report?|Could you give me an update on the report?|"Checking in" sounds friendly, not like pressure.
You want to say you made a mistake at work.|That was my mistake. I'll fix it today.|It's not my fault.|I take responsibility for that error and will correct it.|Owning a mistake builds trust. Add what you'll do.
You answer the phone at work.|Hello, Ana speaking. How can I help?|Yes?|Good morning, Ana Silva speaking.|Say your name so the caller knows who they're talking to.
"""

    const val QUESTIONS = """
You didn't understand something.|Sorry, I didn't quite catch that.|What?|I'm sorry, I didn't quite follow.|"Catch" = hear. "Follow" = understand.
You want someone to explain again.|Could you explain that again?|I don't get it.|Would you mind going over that again?|"Go over" = explain or check again.
You want to check you understood.|So, if I understand correctly, we meet at 10?|-|Just to confirm, the meeting is at 10?|Repeat the key point to check — it avoids mistakes.
You want to know what a word means.|Sorry, what does "ASAP" mean?|-|Could you tell me what that term means?|It's fine to ask. Most people are happy to explain.
You want to ask a personal question.|Do you mind if I ask where you're from?|Where are you from? (to a stranger, abruptly)|May I ask…?|"Do you mind if I ask…" softens personal questions.
You want to ask the time.|Excuse me, do you know what time it is?|What time is it? (to a stranger)|-|Indirect questions sound more polite to strangers.
You want to ask the price.|Could you tell me how much this is?|How much?|-|In indirect questions the word order changes: "how much this is", not "is this".
You want to show interest.|Oh really? Tell me more!|OK.|That sounds interesting — how did it go?|Short reactions and follow-up questions keep the talk going.
You want to ask for more detail.|What do you mean by that?|-|Could you be more specific?|Use a friendly tone. Said sharply, "What do you mean?" can sound like a challenge.
You want to ask for an example.|Could you give me an example?|-|Would you mind giving an example?|Examples help you understand without asking "What?" again.
You want to ask for spelling.|Sorry, how do you spell that?|-|Could you spell that for me, please?|Very common with names and emails.
You missed part of the instructions.|Sorry, could you say the last part again?|Repeat everything.|Sorry, I missed the last part — could you repeat it?|Be specific about what you missed.
You want to check you can do something.|Is it OK if I open the window?|I open the window.|Would it be all right if I opened the window?|Ask before acting in someone else's space.
You want to ask someone's opinion politely.|How do you feel about the new plan?|-|What's your view on the new plan?|Open questions get longer, more honest answers.
You want to show you're listening.|Right. / I see. / Really?|(silence)|-|Small listening noises tell the speaker you're with them.
You want to ask what someone said in a noisy place.|Sorry, it's a bit loud — what did you say?|What?|-|Give the reason (noise) so it doesn't sound like you weren't listening.
You want to ask if someone is free.|Are you free on Thursday?|-|Would Thursday work for you?|"Would X work for you?" is perfect for planning at work.
You want to ask how something works.|Could you show me how this works?|-|Would you mind walking me through it?|"Walk me through" = explain step by step.
You want to ask if you're right.|Am I right in thinking the shop closes at 6?|-|Correct me if I'm wrong, but…|Polite ways to check a fact you're not sure about.
You want to ask a question in a meeting.|Could I ask a quick question?|Question!|I have a question, if I may.|Wait for a pause and ask first.
You want to ask why without sounding rude.|Could I ask why?|Why?|Could you help me understand why?|A bare "Why?" can sound like you're challenging someone.
You are asked if you understand but you don't.|Not completely — could you go over the second part?|Yes. (when it's not true)|-|It's better to say so than to pretend. People appreciate honesty.
You want to ask how someone is after a hard time.|How are you feeling now?|-|How are you holding up?|"Holding up" asks how someone copes with something difficult.
"""

    const val APOLOGIES = """
You are a few minutes late meeting a friend.|Sorry I'm late!|-|-|For small things, a quick, honest sorry is enough.
You are very late for something important.|I'm so sorry I'm late. The train was cancelled.|Sorry. (and nothing else)|I sincerely apologise for being late.|For bigger problems, give a short reason and a stronger sorry.
You forgot a friend's birthday.|I'm so sorry I forgot your birthday! Can I take you out for lunch?|-|-|A good apology: say sorry, take responsibility, offer to make it right.
You made a mistake in a work email.|Apologies for the mistake in my last email. Here's the right version.|-|Please accept my apologies for the error.|Correct it fast and keep it short.
Someone apologises and it's no problem.|No worries at all!|-|That's perfectly fine.|Show the matter is closed. Don't make them feel worse.
Someone apologises but you are still a bit upset.|Thanks for saying sorry. I appreciate it.|It's fine. (when it isn't)|Thank you for the apology.|Accept the apology without pretending nothing happened.
You misunderstood someone.|Oh, sorry — I misunderstood. You meant Friday, not Thursday.|-|My apologies, I misunderstood.|Name the misunderstanding so it's clear for both of you.
Someone misunderstood you.|Sorry, I wasn't very clear. What I meant was…|You didn't understand me.|Let me clarify what I meant.|Take the blame for being unclear, even if it was them.
You said something that upset someone.|I'm sorry. I didn't mean it like that.|You're too sensitive.|I apologise — that came out wrong.|"That came out wrong" = I said it badly, not what I meant.
You need to complain about bad service.|I'm sorry, but I think there's a problem with my order.|This is wrong. Fix it.|I'm afraid there seems to be a problem with my order.|"I'm afraid there seems to be…" is a soft, effective complaint.
A customer complains to you.|I'm really sorry about that. Let me sort it out.|Not my problem.|I apologise for the inconvenience. I'll fix this right away.|Say sorry, then act. "Sort it out" = fix it.
You can't come to an event.|I'm so sorry, but I can't make it on Saturday.|I'm not coming.|Unfortunately I'm unable to attend.|"Make it" = be able to come.
You cancel plans at the last minute.|I'm really sorry to cancel so late. Can we reschedule?|Can't come today.|My apologies for the short notice.|Offer another time to show you still care.
You interrupt someone by mistake.|Sorry, go ahead.|-|Sorry, please continue.|Let them finish first.
You call a wrong number.|Oh, sorry — wrong number.|(hang up)|My apologies, I've dialled the wrong number.|Say sorry before you hang up.
You step on someone's foot.|Oh, I'm so sorry! Are you OK?|-|-|Ask if they're OK after an accident.
You keep someone waiting.|Sorry to keep you waiting.|-|Thank you for your patience.|"Thank you for your patience" turns an apology into thanks.
You want to apologise for a strong reaction.|Sorry I snapped earlier. I was stressed.|-|I apologise for my reaction earlier.|"Snap" = speak angrily. Name what you did.
Someone apologises for a big mistake.|It's OK — these things happen.|-|I understand. Let's focus on fixing it.|Accept and move the conversation forward.
You want to say sorry for someone's loss.|I'm so sorry for your loss.|-|Please accept my condolences.|This is the standard kind phrase when someone has died.
You are not sure if you offended someone.|I hope I didn't upset you earlier.|-|I hope my comment didn't come across badly.|Checking shows you care about the relationship.
You want to explain a misunderstanding.|I think there's been a bit of a mix-up.|You made a mistake.|There seems to have been a misunderstanding.|"Mix-up" blames nobody. Very useful word.
Someone says sorry for bothering you.|Not at all! What can I do for you?|-|No trouble at all.|Make them feel welcome.
You need to say sorry for not replying.|Sorry for the slow reply!|-|Apologies for the delay in getting back to you.|Common at the start of an email reply.
"""

    const val NATURAL = """
You want to say you understand.|Got it. / Makes sense.|I have understood.|Understood.|Short replies sound natural. "I have understood" is not used.
You want to say you agree to a plan.|Sounds good! / Works for me.|I accept your proposal.|That works for me.|"Sounds good" is the most common natural reply.
You want to say you're happy.|I'm really pleased. / I'm so happy!|I am very happy for this.|I'm delighted.|"Happy about/for", not "happy for this".
You want to say you're busy.|I'm a bit swamped right now.|I am very occupied.|I'm quite busy at the moment.|"Occupied" is for seats and toilets, not people's schedules.
You want to say goodbye at work.|See you tomorrow!|Goodbye, I am going home now.|Have a good evening.|Natural goodbyes are short and often mention the next time.
You want to say you'll do something.|I'll do it later. / I'll take care of it.|I will make it later.|I'll handle it.|Use "I'll" (contraction). "I will" sounds very strong or formal.
You agree with someone's negative comment.|Me neither. / Neither do I.|Me too. (for a negative)|-|"I don't like it." → "Me neither", not "Me too".
You want to say something doesn't matter.|It doesn't matter. / Never mind.|It's not important for me.|It's not a problem.|"Never mind" also means "forget what I said".
You want to ask how someone's day was.|How was your day?|How did you pass your day?|-|"Pass the day" is a translation. Native speakers say "How was your day?"
You want to say you're coming.|I'm on my way!|I am coming now in the way.|I'll be there shortly.|"On my way" = travelling to you now.
You want to say you're tired.|I'm exhausted. / I'm worn out.|I am very tired-ed.|I'm quite tired.|"Exhausted" and "worn out" mean very tired. Don't add "very" to "exhausted".
You want to ask someone to wait a moment.|Hang on a sec.|Please wait one second time.|Just a moment, please.|"Hang on" and "one sec" are very common in casual speech.
You want to say you made a decision.|I've decided to go.|I took the decision to go.|I've made the decision to go.|In English you "make" a decision (UK sometimes "take", but "make" is safest).
You want to say you'd like something.|I'd love a coffee.|I would like to have a coffee please thank you.|I'd like a coffee, please.|Contractions ("I'd") sound more natural than "I would".
You want to start a sentence naturally.|So, … / Well, … / Actually, …|Firstly, I want to say that…|To begin with, …|Small words like "so", "well", "actually" make speech flow.
You want to say "it's possible".|Maybe. / Could be.|It is a possibility that yes.|It's possible.|Short answers are fine and natural in conversation.
You want to say someone is right.|Fair enough. / Good point.|Your affirmation is correct.|That's a fair point.|"Fair enough" accepts what someone said, even if you're not excited.
You want to say "I don't know".|I'm not sure. / No idea, sorry.|I don't know. (flat)|I'm afraid I don't know.|"I'm not sure" sounds softer than "I don't know".
You want to ask someone to come in.|Come on in!|You can enter.|Please come in.|"Enter" is for signs and forms. People say "come in".
You want to offer help naturally.|Want a hand?|Do you need my help?|Can I help you with that?|"Want a hand?" is short, friendly and common.
You want to describe a nice place.|It's really nice there. / It's lovely.|It's a very beautiful place where it's nice.|It's a beautiful spot.|Keep it simple. One good adjective is better than many.
You want to say you're interested.|I'm interested in photography.|I'm interesting in photography.|I have a keen interest in photography.|Interested = how you feel. Interesting = what causes the feeling.
You want to react to surprising news.|No way! / Really?|This is very surprising information.|That's quite a surprise.|Short reactions sound natural and show emotion.
You want to say you have to leave.|I'd better go.|I must to go.|I'm afraid I have to leave.|"I'd better" is natural. Never "must to".
You finish a casual message to a friend.|Speak soon! / Take care!|Best regards, Ana|-|Formal sign-offs in friendly messages sound cold or strange.
You want to say "of course" naturally.|Sure! / Of course!|Obviously.|Certainly.|"Obviously" can sound like the question was stupid.
"""
}

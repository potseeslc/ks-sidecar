import unittest
from bridge import simplify,HIDDEN
class Tests(unittest.TestCase):
 def test_expected_fields(self):
  self.assertEqual(simplify({'phase':'speaking','speaker':'Alex','speakerColor':'#56814F','command':'What is the weather?','answer':'Clear today.'}),dict(phase='speaking',speaker='Alex',color='#56814F',command='What is the weather?',answer='Clear today.'))
 def test_hidden_clears_private_text(self):
  self.assertEqual(simplify({'phase':'hidden','command':'private','answer':'private','speaker':'Alex'}),HIDDEN)
 def test_bounds_and_unicode(self):
  r=simplify({'phase':'speaking','speaker':None,'command':'☀'*2000,'answer':'é'*7000})
  self.assertEqual(len(r['command']),1200);self.assertEqual(len(r['answer']),6000);self.assertEqual(r['speaker'],'')
 def test_rich_results_not_forwarded(self):
  self.assertNotIn('results',simplify({'phase':'speaking','results':[{'huge':'x'*10000}]}))
if __name__=='__main__':unittest.main()

class LevelTests(unittest.TestCase):
 def test_levels_are_bounded(self):
  from bridge import valid_level
  self.assertEqual(valid_level(-.5),0.)
  self.assertEqual(valid_level(2),1.)
  self.assertEqual(valid_level(.2718),.272)
 def test_reject_invalid_levels(self):
  from bridge import valid_level
  for value in (None,'0.5',True,float('nan'),float('inf'),{}):
   self.assertIsNone(valid_level(value))
